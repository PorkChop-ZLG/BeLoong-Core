package com.zonlong.beloong.route;

import com.zonlong.beloong.npcstory.NpcScripts;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** 路线由 NpcScripts 与引用它的剧本成批发布。命令和 AI 共用这份只读视图。 */
public final class NpcRouteLoader {
    public static final NpcRouteLoader INSTANCE = new NpcRouteLoader();

    private NpcRouteLoader() {}

    @Nullable
    public NpcRoute get(@Nullable ResourceLocation id) {
        return id == null ? null : NpcScripts.routes().get(id);
    }

    public List<String> nameStrings() {
        return NpcScripts.routes().keySet().stream().map(ResourceLocation::toString).sorted().toList();
    }
}
