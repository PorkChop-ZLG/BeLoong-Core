package com.zonlong.beloong.cg;

import java.util.Collection;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.function.Function;

/** 一次服务端 CG 遍历内按实体身份共享观察者快照。少量观众直接复用原版列表。 */
final class ProjectionWatchers<A,V> {
    private final Map<A,Collection<V>> cache = new IdentityHashMap<>();
    private final Function<A,Collection<V>> load;

    ProjectionWatchers(Function<A,Collection<V>> source) {
        load = anchor -> {
            var watchers = source.apply(anchor);
            return watchers.size() > 4 ? new HashSet<>(watchers) : watchers;
        };
    }

    boolean contains(A anchor, V viewer) {
        return cache.computeIfAbsent(anchor,load).contains(viewer);
    }
}
