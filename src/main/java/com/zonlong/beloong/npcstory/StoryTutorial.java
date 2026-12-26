package com.zonlong.beloong.npcstory;

import by.dragonsurvivalteam.dragonsurvival.common.capability.DragonStateProvider;
import by.dragonsurvivalteam.dragonsurvival.server.handlers.ServerFlightHandler;
import com.viscriptshop.event.neoforge.ShopServerEvent;
import com.viscriptshop.util.ViScriptShopServerUtil;
import com.zonlong.beloong.cg.CgCompletionHandler;
import com.zonlong.beloong.tutorial.TutorialDefinition;
import com.zonlong.beloong.tutorial.TutorialDefinition.Trade;
import com.zonlong.beloong.tutorial.TutorialFlight;
import com.zonlong.beloong.tutorial.ArenaMagic;
import by.dragonsurvivalteam.dragonsurvival.registry.attachments.TreasureRestData;
import by.dragonsurvivalteam.dragonsurvival.registry.attachments.FlightData;
import by.dragonsurvivalteam.dragonsurvival.registry.attachments.MagicData;
import by.dragonsurvivalteam.dragonsurvival.common.blocks.TreasureBlock;
import com.zonlong.beloong.tutorial.TutorialPayload;
import com.zonlong.beloong.tutorial.TutorialRuntime;
import java.util.*;
import java.util.function.Predicate;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** One foreground lesson per player. Keep irreversible receipts across stage and lease changes. */
public final class StoryTutorial {
    private static final String COMPLETE_FLAG = "beloong_prologue_complete";
    private static final String BUY_LESSON = "beloong:prologue/shop_buy";
    private static final String SELL_LESSON = "beloong:prologue/shop_sell";
    private static final Map<UUID,TutorialPayload> shown = new HashMap<>();
    private static final Map<UUID,UUID> shops = new HashMap<>();
    private static final Map<UUID,Integer> sequences = new HashMap<>();
    private static final UUID EMPTY = new UUID(0,0);

    private static final Map<UUID,UUID> storyOwners = new HashMap<>();

    private record Active(TutorialRuntime.Session session, NpcScripts.Stage stage, CompoundTag state, TutorialDefinition def) {
        UUID visit() { return session.visit(); }
        CompoundTag receipts() { return session.receipts(); }
        String type() { return def.goal().type(); }
    }

    private static Active current(ServerPlayer p) {
        var session = TutorialRuntime.get(p);
        UUID owned = storyOwners.get(p.getUUID());
        if (session != null && !session.visit().equals(owned)) {
            if (session.done()) {
                TutorialRuntime.cancel(p,session.visit());
            } else {
                return new Active(session,null,session.state(),TutorialDefinition.get(session.lesson()));
            }
        }
        var saved = StoryProgress.saved(p);
        if (p.isAlive() && !p.isSpectator() && saved != null) {
            for (var entry : NpcScripts.lines().entrySet()) {
                String key = entry.getKey();
                if (!StoryProgress.inWorld(p,entry.getValue())) continue;
                if (!saved.contains(key)) continue;
                var book = saved.getCompound(key);
                if (StoryProgress.DONE.equals(book.getString("stage"))) continue;
                var stage = entry.getValue().at(book.getString("stage"));
                if (stage == null || stage.tutorial == null || !StoryProgress.active(p,key,stage.id)) continue;
                var lesson = TutorialDefinition.get(stage.tutorial);
                if (lesson == null) continue;
                UUID visit = book.getUUID("visit");
                if (owned != null && session != null && (!visit.equals(owned) || book != session.state()
                        || !stage.tutorial.equals(session.lesson()))) TutorialRuntime.cancel(p,owned);
                session = TutorialRuntime.start(p,visit,stage.tutorial,book,facts(p));
                if (session == null) return null;
                storyOwners.put(p.getUUID(), visit);
                return new Active(session,stage,book,lesson);
            }
        }
        if (owned != null) {
            TutorialRuntime.cancel(p,owned);
            storyOwners.remove(p.getUUID());
        }
        return null;
    }

    static CompoundTag facts(ServerPlayer p) {
        return StoryProgress.child(StoryProgress.data(p),"tutorial");
    }

    private static boolean bought(CompoundTag f) { return f.getBoolean("purchased"); }
    private static boolean hasShield(ServerPlayer p) {
        return p.getInventory().contains(stack -> stack.is(Items.SHIELD));
    }

    private static boolean reached(ServerPlayer p, Active a, CompoundTag f) {
        return switch (a.type()) {
            case "talk" -> a.stage != null && p.level().getGameTime() - a.state.getLong("started") >= a.stage.delay;
            case "growth" -> grown(p,a.def) && !ScenePlayback.playing(p);
            case "curse" -> a.state.getBoolean("abilityClosed") && curseComplete(p,a);
            case "dragon" -> DragonStateProvider.isDragon(p) && (a.def.goal().items() == null
                    || a.def.goal().items().contains(DragonStateProvider.getData(p).speciesKey().location().toString()));
            case "dragon_flying" -> airborne(p);
            case "dragon_gliding" -> ServerFlightHandler.isGliding(p) && airborne(p);
            case "consume" -> f.getBoolean("ate");
            case "purchase" -> bought(f);
            case "sell" -> f.getBoolean("sold");
            case "craft" -> f.getBoolean("crafted");
            case "rejection" -> f.getBoolean("rejected");
            case "waystone" -> a.state.getBoolean("event");
            case "land" -> true;
            case "ability_cast" -> a.state.getBoolean("castSeen")
                    || ArenaMagic.cast(p,a.def.goal().ability(),a.def.goal().fallback_slot(),a.state);
            case "ability_slot" -> a.state.getBoolean("abilityClosed")
                    && ArenaMagic.equipped(p,a.def.goal().ability(),a.def.goal().slot());
            case "arena_combat" -> ArenaEncounter.tick(p,a.session(),a.def.goal());
            case "treasure_rest" -> onPile(p,a.def.goal()) && TreasureRestData.getData(p).isResting();
            case "treasure_wake" -> !TreasureRestData.getData(p).isResting();
            default -> false;
        };
    }

    private static boolean curseComplete(ServerPlayer p, Active a) {
        var goal = a.def.goal();
        return StoryProgress.earned(p,goal.advancement()) && ArenaMagic.level(p,goal.ability()) >= 8;
    }

    static boolean grown(ServerPlayer p, TutorialDefinition lesson) {
        return StoryProgress.earned(p,lesson.goal().advancement());
    }

    static boolean airborne(ServerPlayer p) {
        return DragonStateProvider.isDragon(p) && TutorialFlight.airborne(p);
    }

    private static String takeoff(ServerPlayer p) {
        return FlightData.getData(p).isWingsSpread() ? "takeoff" : "flight";
    }

    private static String growthGuide(Active a) {
        if (a.state.getBoolean("hint0")) {
            a.state.putBoolean("naturalTime",true);
            return "growth_rest";
        }
        return "growth";
    }

    private static boolean onPile(ServerPlayer p, TutorialDefinition.Goal goal) {
        return goal.contains(p.getX(),p.getY(),p.getZ()) && p.getBlockStateOn().getBlock() instanceof TreasureBlock;
    }

    private static void display(ServerPlayer p, TutorialPayload next) {
        var old = shown.get(p.getUUID());
        if (next == null && old != null) {
            shown.remove(p.getUUID());
            PacketDistributor.sendToPlayer(p,new TutorialPayload(EMPTY,"",0,0,List.of()));
        } else if (next != null && !next.equals(old)) {
            shown.put(p.getUUID(),next);
            PacketDistributor.sendToPlayer(p,next);
        }
    }

    @SubscribeEvent(priority = net.neoforged.bus.api.EventPriority.LOW)
    public void tick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        Active a = current(p);
        if (a == null) {
            shops.remove(p.getUUID());
            display(p,null);
            return;
        }
        CompoundTag f = a.receipts();
        var state = a.state;
        // The route loop runs every five ticks. Remember even a one-tick takeoff on this visit.
        if (a.stage != null && a.stage.route_after_flight && !state.hasUUID("guide")
                && !state.getBoolean("tookOff") && airborne(p)) state.putBoolean("tookOff",true);
        boolean achieved = reached(p,a,f);
        boolean buy = a.type().equals("purchase"), sell = a.type().equals("sell");
        boolean trade = buy || sell;
        String guide = a.def.guide();
        // 只在首次吐息教学等待自然停喷。保留本幕生效凭据，短按后不要求再喷一次。
        if (achieved && a.session.lesson().equals("beloong:prologue/breath_cast")) {
            state.putBoolean("castSeen",true);
            boolean casting = MagicData.getData(p).isCasting();
            int idle = casting ? 0 : Math.min(ArenaMagic.CAST_RELEASE_TICKS,state.getInt("castIdle")+1);
            state.putInt("castIdle",idle);
            guide = casting ? "breath_release" : "";
            achieved = idle >= ArenaMagic.CAST_RELEASE_TICKS;
            // 剧情每五刻推进一次，切幕前重新施法也要重新等待。
            if (!achieved) state.remove("lessonDone");
        }
        // 等待玩家主动交谈；到达提示时机后开放入口，实际切幕仍由对话结果决定。
        if (a.type().equals("talk")) {
            if (!achieved || state.getBoolean("answered")) guide = "";
        } else if (a.type().equals("land")) {
            if (p.onGround() || !ServerFlightHandler.isFlying(p) || state.getInt("landTicks") >= 80) guide = "";
            else state.putInt("landTicks",state.getInt("landTicks")+1);
        } else if (achieved) {
            guide = "";
        }
        if (trade && achieved && a.visit().equals(shops.get(p.getUUID()))) {
            guide = sell ? "sell_done" : "shop_done";
        } else if (achieved) {
            state.putBoolean("lessonDone",true);
            if (trade && a.stage != null && !StoryProgress.inArea(p,a.stage)) guide = "return_white";
        }
        if (sell && !achieved && !hasShield(p)) guide = "pickup_shield";
        if (a.type().equals("rejection")) {
            if (achieved) guide = f.getBoolean("sold") || hasShield(p) ? "talk_mo" : "pickup_shield";
            else if (f.getBoolean("sold") && !hasShield(p)) guide = "craft_shield";
        }
        if (a.type().equals("dragon_flying") && !achieved) guide = takeoff(p);
        if (a.type().equals("dragon_gliding")) {
            if (state.getBoolean("lessonDone")) {
                guide = "";
                int[] stone = a.stage == null ? null : a.stage.waystone;
                if (stone != null && !state.getBoolean("event")
                        && p.distanceToSqr(stone[0]+.5,stone[1],stone[2]+.5) < 144) guide = "arena_stone";
            }
            else if (!airborne(p)) guide = takeoff(p);
        }
        if (!achieved && a.type().equals("ability_slot")
                && ArenaMagic.equipped(p,a.def.goal().ability(),a.def.goal().slot())) guide = "sword_close";
        if (!achieved && a.type().equals("treasure_rest") && onPile(p,a.def.goal())) guide = "bed_use";
        if (!achieved && a.type().equals("growth")) guide = growthGuide(a);
        if (!achieved && a.type().equals("curse") && a.state.getBoolean("abilityOpened")
                && curseComplete(p,a)) guide = "curse_close";
        if (a.def.timeout() > 0 && !achieved && !ScriptTalk.busy(p)) {
            int t = state.getInt("elapsed");
            if (t < a.def.timeout()) state.putInt("elapsed",t+1);
        }
        if (a.session.hidden() || guide.isEmpty() || ScriptTalk.busy(p) || CgCompletionHandler.isPlaying(p)) display(p,null);
        else display(p,new TutorialPayload(a.visit(),guide,f.getInt("qty0"),f.getInt("qty1"),a.def.steps(),
                Objects.toString(a.def.goal().ability(),""),Objects.requireNonNullElse(a.def.goal().slot(),-1)));
    }

    public static void window(ServerPlayer p, UUID visit, boolean open, int sequence) {
        Active a = current(p);
        if (a == null || !a.visit().equals(visit) || !Set.of("purchase","sell","ability_slot","curse").contains(a.type())) return;
        if (sequence <= sequences.getOrDefault(p.getUUID(),0)) return;
        sequences.put(p.getUUID(), sequence);
        if (a.type().equals("ability_slot") || a.type().equals("curse")) {
            if (open) a.state.putBoolean("abilityOpened",true);
            if (a.type().equals("curse") && !a.state.getBoolean("abilityOpened")) return;
            // The client closes only the original dragon menu when it returns to the world.
            a.state.putBoolean("abilityClosed",!open);
            return;
        }
        if (open) shops.put(p.getUUID(),visit);
        else shops.remove(p.getUUID(),visit);
    }

    private static List<Trade> trades(String lesson, String type) {
        var def = TutorialDefinition.get(lesson);
        return def != null && type.equals(def.goal().type()) ? def.goal().trades() : List.of();
    }

    private static int match(List<Trade> goals, String category, String merchant) {
        for (int i=0;i<goals.size();i++) {
            var goal = goals.get(i);
            if (goal.category().equals(category) && goal.merchant().equals(merchant)) return i;
        }
        return -1;
    }

    // During strict procurement only the outstanding materials and the separate shield sale are valid.
    static boolean allowRow(List<Trade> buy, List<Trade> sell, CompoundTag f, int[] cart,
                            String category, String merchant, int count) {
        if (count <= 0) return false;
        int i = match(buy,category,merchant);
        if (i < 0) return match(sell,category,merchant) >= 0;
        if ((long)cart[i]+count+f.getInt("qty"+i) > buy.get(i).count()) return false;
        cart[i] += count;
        return true;
    }

    @SubscribeEvent
    public void before(ShopServerEvent.BuyPre e) {
        var a = current(e.getPlayer());
        if (a == null || e.getShopInfo() != ViScriptShopServerUtil.getShopInfo("beloong") || !"purchase".equals(a.type()) || !a.def.mode().equals("strict")) return;
        var f = a.receipts();
        if (bought(f)) return;
        var buy = a.def.goal().trades();
        List<Trade> sell = a.stage != null && BUY_LESSON.equals(a.session.lesson())
                ? trades(SELL_LESSON,"sell") : List.of();
        int[] cart = new int[buy.size()];
        for (var row : e.getGainSummary().getPurchaseEntries()) {
            if (allowRow(buy,sell,f,cart,row.getCategoryId(),row.getMerchantId(),row.getBuyCount())) continue;
            e.setCanceled(true);
            e.getPlayer().displayClientMessage(net.minecraft.network.chat.Component.translatable("beloong.tutorial.order_limit"),false);
            return;
        }
    }

    // Successful rows can arrive together or long before their lesson. Only store progress up to the goal.
    static void creditRow(List<Trade> buy, List<Trade> sell, CompoundTag f,
                          String category, String merchant, int count) {
        if (count <= 0) return;
        if (match(sell,category,merchant) >= 0) f.putBoolean("sold",true);
        if (bought(f)) return;
        int i = match(buy,category,merchant);
        if (i < 0) return;
        String key = "qty"+i;
        f.putInt(key,(int)Math.min(buy.get(i).count(),(long)f.getInt(key)+count));
        for (int j=0;j<buy.size();j++) {
            if (f.getInt("qty"+j) < buy.get(j).count()) return;
        }
        f.putBoolean("purchased",true);
    }

    @SubscribeEvent
    public void success(ShopServerEvent.BuySuccess e) {
        if (e.getShopInfo() != ViScriptShopServerUtil.getShopInfo("beloong")) return;
        var p = e.getPlayer();
        var a = current(p);
        if (a != null && (a.stage == null || !Set.of(BUY_LESSON,SELL_LESSON).contains(a.session.lesson()))
                && Set.of("purchase","sell").contains(a.type())) {
            // Standalone and unrelated trade lessons keep their own goals and receipts.
            credit(e,a.receipts(),a.type().equals("purchase") ? a.def.goal().trades() : List.of(),
                    a.type().equals("sell") ? a.def.goal().trades() : List.of());
            return;
        }
        var saved = StoryProgress.saved(p);
        if (saved == null) return;
        String stage = saved.getCompound(PrologueExit.NAME).getString("stage");
        if (stage.isEmpty() || StoryProgress.DONE.equals(stage)) return;
        credit(e,facts(p),trades(BUY_LESSON,"purchase"),trades(SELL_LESSON,"sell"));
    }

    private static void credit(ShopServerEvent.BuySuccess e, CompoundTag f, List<Trade> buy, List<Trade> sell) {
        for (var row : e.getGainSummary().getPurchaseEntries()) {
            creditRow(buy,sell,f,row.getCategoryId(),row.getMerchantId(),row.getBuyCount());
        }
    }

    @SubscribeEvent
    public void eat(LivingEntityUseItemEvent.Finish e) {
        if (e.getEntity() instanceof ServerPlayer player) PrologueExit.onUse(player,e.getResultStack());
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        if (recordItem(p,"consume",e.getItem(),"ate")) return;
        var food = TutorialDefinition.get("beloong:prologue/food");
        if (StoryProgress.saved(p) != null && StoryProgress.read(p,"once/food") && food != null
                && food.goal().items().contains(item(e.getItem())))
            facts(p).putBoolean("ate",true);
    }

    private static boolean recordItem(ServerPlayer p, String type, ItemStack stack, String key) {
        var a = current(p);
        if (a == null || !type.equals(a.type()) || !a.def.goal().items().contains(item(stack))) return false;
        if (a.stage == null) {
            a.receipts().putBoolean(key,true);
            return true;
        }
        return false;
    }

    private static String item(ItemStack stack) { return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(); }

    @SubscribeEvent
    public void craft(PlayerEvent.ItemCraftedEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || recordItem(p,"craft",e.getCrafting(),"crafted") || !e.getCrafting().is(Items.SHIELD)) return;
        if (StoryProgress.saved(p) != null && bought(facts(p))) facts(p).putBoolean("crafted",true);
    }

    public static void rejected(ServerPlayer p,ItemStack item) {
        if (recordItem(p,"rejection",item,"rejected") || !item.is(Items.SHIELD) || StoryProgress.saved(p) == null) return;
        if (facts(p).getBoolean("crafted"))
            facts(p).putBoolean("rejected",true);
    }

    static String describe(ServerPlayer p, CompoundTag state, String lesson) {
        var f = facts(p);
        return " | lesson=" + lesson + " passed=" + state.getBoolean("lessonDone")
                + " ticks=" + state.getInt("elapsed") + " activation=" + state.getBoolean("event")
                + " purchases=" + f.getInt("qty0") + "/" + f.getInt("qty1")
                + " ate=" + f.getBoolean("ate") + " crafted=" + f.getBoolean("crafted")
                + " rejected=" + f.getBoolean("rejected") + " sold=" + f.getBoolean("sold");
    }

    static void finish(ServerPlayer p) {
        display(p,null);
        cleanup(p);
    }

    static void cleanup(ServerPlayer p) {
        var lesson = TutorialRuntime.get(p);
        if (lesson != null) lesson.state().remove("abilityClosed");
        TutorialRuntime.disconnect(p);
        storyOwners.remove(p.getUUID());
        shown.remove(p.getUUID());
        sequences.remove(p.getUUID());
        shops.remove(p.getUUID());
    }
    @SubscribeEvent public void exit(PlayerEvent.PlayerLoggedOutEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) cleanup(p);
    }
    // Older saves earned the same advancements before they carried a shop reward.
    static boolean needsShopUnlock(boolean unlocked, Predicate<String> earned) {
        return !unlocked && (earned.test("beloong:beloong/finish_beginner_tutorial")
                || earned.test("beloong:beloong/skip_beginner_tutorial"));
    }

    @SubscribeEvent public void enter(PlayerEvent.PlayerLoggedInEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        if (needsShopUnlock(ViScriptShopServerUtil.hasStageFlag(p, COMPLETE_FLAG),
                id -> StoryProgress.earned(p, id))) {
            ViScriptShopServerUtil.addStageFlag(p, COMPLETE_FLAG);
        }
    }
}
