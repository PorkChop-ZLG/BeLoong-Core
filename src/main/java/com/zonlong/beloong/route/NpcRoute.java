package com.zonlong.beloong.route;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Optional;

/**
 * 一条 NPC 路线（**数据驱动**，从 {@code data/beloong/beloong/npc_route/<名>.json} 加载）。
 * <p>
 * 设计：{@code docs/plans/2026-09-30-npc-route-system-design.md}。
 * 缺省沿用演员自己的移动状态。显式 fly 路线自动起飞，沿三维航点飞行，终点触地收翼。
 *
 * @param dimension     该路线所在的维度；不在这个维度的 NPC 会被**挂起**（设计 D4），不寻路但保留路线
 * @param waypoints     路点序列（至少一个）；**相邻两点的距离必须落在寻路探索半径内**
 *                      —— 半径就是 {@code Attributes.FOLLOW_RANGE}（默认 16），
 *                      原因是 {@code PathNavigation.createPath(...)} 用它当搜索半径
 *                      （{@code PathNavigation.java:151}），而项目**刻意没有调大**它
 *                      （它还决定节点预算 {@code floor(FOLLOW_RANGE * 16)}，构造时只算一次）。
 *                      超了不会报错，只会在复杂地形上反复寻路失败 ⇒ 表现为"卡在半路一直重试"。
 * @param arrivalRadius 抵达判定半径（格，缺省 {@value #DEFAULT_ARRIVAL_RADIUS}）；判定是
 *                      **水平距离** + 一个 Y 容差（见 {@code NpcRouteGoal}），
 *                      因为路点写的是方块坐标，而实体的 y 是脚底高度
 * @param endEmote      <b>可选</b>：走到**终点之后**播放的表情名（如 {@code "sit"}）。
 *                      省略即"什么都不播"（老数据行为一字不变）。播放时机刻意推迟到
 *                      **移动层真的停下**之后 —— 见 {@code NpcRouteGoal.tick()} 的说明。
 *                      名字不做校验：表情是**资产**（哪条动画存在由实体模型决定），
 *                      与 {@code /beloong npc … play} 同口径；名字对不上时由
 *                      {@code EmoteAnimationLookup} 在客户端打一条英文 WARN，不会崩。
 */
public record NpcRoute(ResourceLocation dimension, List<Vec3> waypoints, double arrivalRadius,
                       Optional<String> endEmote, String movement, Optional<FlightSpeed> flightSpeed) {

    /** 零基航点下标 [from, until)，指飞往该点的航段。未配置的航段使用普通飞行速度。 */
    public record FlightSpeed(double multiplier, int from, int until) {
        private static final Codec<FlightSpeed> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.DOUBLE.fieldOf("multiplier").forGetter(FlightSpeed::multiplier),
                Codec.INT.fieldOf("from").forGetter(FlightSpeed::from),
                Codec.INT.fieldOf("until").forGetter(FlightSpeed::until)
        ).apply(instance, FlightSpeed::new));
    }

    public boolean airborne() {
        return "fly".equals(movement);
    }

    public double flightMultiplier(int index) {
        FlightSpeed speed = flightSpeed.orElse(null);
        return speed != null && index >= speed.from && index < speed.until ? speed.multiplier : 1.0D;
    }

    private static DataResult<NpcRoute> validate(NpcRoute route) {
        if (!route.airborne() && !"inherit".equals(route.movement) && !"ground".equals(route.movement)) {
            return DataResult.error(() -> "Unknown route movement: " + route.movement);
        }
        if (route.waypoints.isEmpty()) return DataResult.error(() -> "Route has no waypoints");
        FlightSpeed speed = route.flightSpeed.orElse(null);
        if (speed != null && (!route.airborne() || !Double.isFinite(speed.multiplier) || speed.multiplier <= 0
                || speed.from < 0 || speed.from >= speed.until || speed.until > route.size())) {
            return DataResult.error(() -> "Invalid flight_speed for route: " + speed);
        }
        return DataResult.success(route);
    }

    /** 抵达判定半径的缺省值（格）。 */
    public static final double DEFAULT_ARRIVAL_RADIUS = 2.0D;

    /** 抵达半径的合法范围（格）：负值会被移动层下限折成 1.5，过大的值会一次吞掉多个路点。 */
    public static final double MIN_ARRIVAL_RADIUS = 0.5D;
    public static final double MAX_ARRIVAL_RADIUS = 32.0D;

    /** 统一按范围收敛，避免数据外的构造路径（测试/命令）留下非法半径。 */
    public NpcRoute {
        arrivalRadius = Math.max(MIN_ARRIVAL_RADIUS, Math.min(MAX_ARRIVAL_RADIUS, arrivalRadius));
    }

    private static DataResult<Double> validateArrivalRadius(double value) {
        return value >= MIN_ARRIVAL_RADIUS && value <= MAX_ARRIVAL_RADIUS
                ? DataResult.success(value)
                : DataResult.error(() -> "arrival_radius must be within ["
                        + MIN_ARRIVAL_RADIUS + ", " + MAX_ARRIVAL_RADIUS + "], got " + value);
    }

    /**
     * 单个路点：{@code [x, y, z]}。
     * <p>
     * 用原版惯用的"三元数组"而不是 {@code {"x":…,"y":…,"z":…}} —— 与 {@code /setblock}、
     * {@code /summon} 的坐标写法一致，一行一个路点、肉眼可核对。
     * <p>
     * 刻意**不**用 {@code Vec3.CODEC}：那个 codec 的解码形态是 {@code {"x":…}} 之类的对象，
     * 与本文件想要的数组位形不符。
     */
    private static final Codec<Vec3> WAYPOINT_CODEC = Codec.DOUBLE.listOf().comapFlatMap(
            numbers -> numbers.size() == 3 && numbers.stream().allMatch(Double::isFinite)
                    ? DataResult.success(new Vec3(numbers.get(0), numbers.get(1), numbers.get(2)))
                    : DataResult.error(() -> "a waypoint must be finite [x, y, z], got "
                            + numbers.size() + " number(s)"),
            vec -> List.of(vec.x, vec.y, vec.z));

    public static final Codec<NpcRoute> CODEC = RecordCodecBuilder.<NpcRoute>create(instance -> instance.group(
            ResourceLocation.CODEC.fieldOf("dimension").forGetter(NpcRoute::dimension),
            WAYPOINT_CODEC.listOf().fieldOf("waypoints").forGetter(NpcRoute::waypoints),
            Codec.DOUBLE.validate(NpcRoute::validateArrivalRadius)
                    .optionalFieldOf("arrival_radius", DEFAULT_ARRIVAL_RADIUS)
                    .forGetter(NpcRoute::arrivalRadius),
            Codec.STRING.optionalFieldOf("end_emote").forGetter(NpcRoute::endEmote),
            Codec.STRING.optionalFieldOf("movement", "inherit").forGetter(NpcRoute::movement),
            FlightSpeed.CODEC.optionalFieldOf("flight_speed").forGetter(NpcRoute::flightSpeed)
    ).apply(instance, NpcRoute::new)).validate(NpcRoute::validate);

    /** 路点总数。 */
    public int size() {
        return this.waypoints.size();
    }

    /** 第 {@code index} 个路点；越界返回 {@code null}（调用方据此判定"已抵达终点"）。 */
    public Vec3 waypoint(int index) {
        return index >= 0 && index < this.waypoints.size() ? this.waypoints.get(index) : null;
    }
}
