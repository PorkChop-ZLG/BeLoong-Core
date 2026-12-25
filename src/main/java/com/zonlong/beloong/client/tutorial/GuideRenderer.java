package com.zonlong.beloong.client.tutorial;

import by.dragonsurvivalteam.dragonsurvival.config.ClientConfig;
import by.dragonsurvivalteam.dragonsurvival.input.Keybind;
import by.dragonsurvivalteam.dragonsurvival.registry.attachments.MagicData;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.List;

/** Shared HUD and screen ornament. Pixel-sized cuts keep the outlines crisp at all GUI scales. */
final class GuideRenderer {
    private static final int TEXT = 0xF2EFE6, GOLD = 0xE8C887, EDGE = 0xCBA96D, JADE = 0x76D8CC;
    private static final String PREFIX = "beloong.tutorial.";
    private static final String FLIGHT = "dragonsurvival.keybind.toggle_flight";
    private static final String TALK = "key.beloong.npc.talk";
    private static final String INSERT = "\u0001";
    private static final java.util.Map<String,com.zonlong.beloong.tutorial.TutorialDefinition.Step> hints =
            new java.util.HashMap<>();

    static void configure(List<com.zonlong.beloong.tutorial.TutorialDefinition.Step> steps) {
        hints.clear();
        for (var step : steps) hints.put(step.target(),step);
    }

    private record Piece(String text, int width, boolean key, boolean down) {}

    static void hud(GuiGraphics g, String id, long age, long fading) {
        hud(g, id, age, fading, "");
    }

    static void hud(GuiGraphics g, String id, long age, long fading, String heading) {
        var mc = Minecraft.getInstance();
        Font font = mc.font;
        KeyMapping first = switch (id) {
            case "flight", "land" -> mapping(FLIGHT);
            case "takeoff" -> mc.options.keyJump;
            case "glide" -> mc.options.keySprint;
            case "talk_mo", "talk_white", "shop_buy", "shop_sell" -> mapping(TALK);
            case "food", "arena_stone" -> mc.options.keyUse;
            case "craft_shield" -> mc.options.keyInventory;
            default -> null;
        };
        KeyMapping second = id.equals("glide") ? mc.options.keyUp : null;
        var hint = hints.get(id);
        if (id.equals("breath_release")) {
            first = Keybind.USE_ABILITY.get();
            if (Boolean.TRUE.equals(ClientConfig.alternateCastMode) && mc.player != null) {
                first = switch (MagicData.getData(mc.player).getSelectedAbilitySlot()) {
                    case 0 -> Keybind.ABILITY1.get();
                    case 1 -> Keybind.ABILITY2.get();
                    case 2 -> Keybind.ABILITY3.get();
                    case 3 -> Keybind.ABILITY4.get();
                    default -> first;
                };
            }
        } else if (hint != null && !hint.keys().isEmpty()) {
            first = mapping(hint.keys().getFirst());
            second = hint.keys().size() > 1 ? mapping(hint.keys().get(1)) : null;
        }
        String[] segments = message(id,INSERT,INSERT).getString().split(INSERT,-1);
        int max = Math.max(36, g.guiWidth()-36);
        List<Piece> pieces = new ArrayList<>();
        for (int i = 0; i < segments.length; i++) {
            if (!segments[i].isEmpty()) pieces.add(new Piece(segments[i],font.width(segments[i]),false,false));
            if (i+1 == segments.length) break;
            KeyMapping key = i == 0 ? first : second;
            String label = id.equals("shop_done") || id.equals("sell_done") ? "Esc"
                    : key == null || key.isUnbound() ? message("unbound").getString() : key.getTranslatedKeyMessage().getString();
            if (font.width(label) > max-12) label = font.plainSubstrByWidth(label,max-21)+"…";
            pieces.add(new Piece(label,font.width(label)+12,true,key != null && key.isDown()));
        }
        int total = pieces.stream().mapToInt(Piece::width).sum();
        String title = heading.isEmpty() ? "" : message(heading).getString();
        int titleWidth = font.width(title);
        int width = Math.max(total, titleWidth);
        float scale = Math.min(1f,(float)max/Math.max(width,1));
        int alpha = (int)(255*Mth.clamp(fading < 0 ? age/200f : 1f-fading/250f,0f,1f));
        if (alpha < 8) return;
        int y = Math.min(g.guiHeight()-55,Math.round(g.guiHeight()*.675f)) + (fading < 0 ? (255-alpha)/64 : 0);
        g.pose().pushPose();
        try {
            g.pose().translate(g.guiWidth()/2f,Math.max(y,17),0);
            g.pose().scale(scale,scale,1);
            int x = -total/2;
            int extra = title.isEmpty() ? 0 : 14;
            panel(g,GuideBox.at(-width/2-11,-14-extra,width+22,28+extra),alpha,fading>=0 ? 0x93DFB5 : EDGE);
            if (!title.isEmpty()) g.drawString(font,title,-titleWidth/2,-21,argb(alpha,GOLD),false);
            for (Piece p : pieces) {
                if (p.key) {
                    int top = p.down ? -7 : -8;
                    g.fill(x+2,top,x+p.width-2,8,argb(alpha,p.down ? 0x33564F : 0x263942));
                    outline(g,new GuideBox(x+2,top,x+p.width-2,8),argb(alpha,p.down ? JADE : EDGE));
                    g.drawString(font,p.text,x+6,top+4,argb(alpha,GOLD),false);
                } else g.drawString(font,p.text,x,-4,argb(alpha,TEXT),false);
                x += p.width;
            }
        } finally {
            g.pose().popPose();
        }
    }

    private static KeyMapping mapping(String name) {
        for (var mapping : Minecraft.getInstance().options.keyMappings) if (name.equals(mapping.getName())) return mapping;
        return null;
    }

    static void screen(GuiGraphics g, GuideFrame frame, int mx, int my, long time, boolean flash, boolean purchase,
                       int wood, int iron) {
        var font = Minecraft.getInstance().font;
        if (frame.message.equals("shop_done") || frame.message.equals("sell_done")) {
            hud(g,frame.message,200,-1);
            return;
        }
        GuideBox canvas = GuideBox.at(0,0,g.guiWidth(),g.guiHeight());
        var holes = frame.targets.stream().map(r -> r.clip(canvas)).filter(r -> !r.empty()).toList();
        int shade = frame.strict ? 0x78000000 : frame.shade;
        if (shade != 0 && !holes.isEmpty()) {
            for (var r : canvas.shadeOutside(holes)) g.fill(r.x(),r.y(),r.right(),r.bottom(),shade);
        }
        int line = argb(202 + (int)(45*Math.sin(time/360.0)),flash ? GOLD : JADE);
        for (GuideBox r : holes) {
            boolean source = frame.dragging && r == holes.getFirst();
            boolean target = frame.dragging && !source;
            outline(g,r.expand(2),argb(target ? 155 : 58, target ? GOLD : JADE));
            outline(g,r.expand(1),source ? argb(95, JADE) : target ? argb(255, GOLD) : line);
        }
        if (frame.arrow && !holes.isEmpty()) {
            var r = holes.getFirst();
            int x = r.cx(), y = r.y()-5+(int)(2*Math.sin(time/215.0));
            for (int i = 0; i < 4; i++) g.fill(x-i,y-i,x+i+1,y-i+1,line);
        }
        List<GuideBox> avoid = new ArrayList<>(holes);
        if (frame.message.equals("sword_drag") && holes.size() == 2) {
            GuideBox source = frame.dragging ? GuideBox.at(mx-17,my-17,34,34) : holes.getFirst();
            GuideBox destination = holes.getLast();
            dragArrow(g,source,destination,time);
            avoid.add(source.union(destination));
        } else if (frame.message.equals("sword_scroll") && !holes.isEmpty()) {
            GuideBox column = holes.getFirst();
            GuideBox mouse = GuideBox.at(column.right()+6,column.cy()-8,11,17);
            g.fill(mouse.x(),mouse.y(),mouse.right(),mouse.bottom(),0xEB101B22);
            outline(g,mouse,argb(230,GOLD));
            int y = mouse.y()+5+(int)(2*Math.sin(time/180.0));
            g.fill(mouse.cx()-1,y,mouse.cx()+2,y+4,argb(255,JADE));
            avoid.add(mouse);
        }
        avoid.addAll(frame.allowed);
        avoid.add(GuideBox.at(mx-6,my-6,14,14));
        int width = Math.min(184,canvas.width()-30);
        if (width < 28 || canvas.height()<38) return;
        List<FormattedCharSequence> lines = new ArrayList<>(font.split(message(frame.message),width));
        if (purchase) lines.addAll(font.split(message("counts",wood,iron),width));
        int cardWidth = 20 + lines.stream().mapToInt(font::width).max().orElse(0);
        GuideBox card = canvas.expand(-5).placeCard(cardWidth,lines.size()*12+10,avoid);
        if (card == null) return;
        panel(g,card,255,EDGE);
        int y = card.y()+7;
        for (var text : lines) {
            g.drawString(font,text,card.x()+10,y,argb(255,y==card.y()+7 ? TEXT : GOLD),false);
            y += 12;
        }
    }

    private static void dragArrow(GuiGraphics g, GuideBox source, GuideBox target, long time) {
        int dx = target.cx()-source.cx(), dy = target.cy()-source.cy();
        double distance = Math.hypot(dx,dy);
        if (distance < 1) return;
        int start = source.edgeDistance(dx,dy)+4;
        int tip = (int) distance-target.edgeDistance(dx,dy)-4;
        if (tip-start < 5) return;
        g.pose().pushPose();
        try {
            g.pose().translate(source.cx(),source.cy(),0);
            g.pose().mulPose(new Quaternionf().rotationZ((float)Math.atan2(dy,dx)));
            int color = argb(255,GOLD);
            g.fill(start,-1,tip,1,argb(160,EDGE));
            for (int x = start+(int)(time/50%8); x < tip-5; x += 8)
                g.fill(x,-1,Math.min(x+4,tip-5),1,color);
            for (int i = 0; i <= 4; i++) g.fill(tip-i,-i,tip-i+1,i+1,color);
        } finally {
            g.pose().popPose();
        }
    }

    private static Component message(String name, Object... args) {
        var hint = hints.get(name);
        return Component.translatable(hint == null ? PREFIX+name : hint.text(),args);
    }

    private static int argb(int alpha, int color) { return (alpha<<24) | color; }

    private static void panel(GuiGraphics g, GuideBox r, int alpha, int edge) {
        int x = r.x(), y = r.y(), right = r.right(), bottom = r.bottom();
        int bg = argb(alpha*9/10,0x101B22);
        g.fill(x+2,y,right-2,bottom,bg);
        g.fill(x,y+2,x+2,bottom-2,bg);
        g.fill(right-2,y+2,right,bottom-2,bg);
        int border = argb(alpha*7/10,edge);
        g.fill(x+2,y,right-2,y+1,border);
        g.fill(x+2,bottom-1,right-2,bottom,border);
        for (int side : new int[]{x,right-1}) {
            g.fill(side,y+2,side+1,bottom-2,border);
            int p = side == x ? x+4 : right-5;
            g.fill(p-1,r.cy(),p+2,r.cy()+1,argb(alpha,edge));
            g.fill(p,r.cy()-1,p+1,r.cy()+2,argb(alpha,edge));
        }
    }

    private static void outline(GuiGraphics g, GuideBox r, int color) {
        g.renderOutline(r.x(),r.y(),r.width(),r.height(),color);
    }

    private GuideRenderer() {}
}
