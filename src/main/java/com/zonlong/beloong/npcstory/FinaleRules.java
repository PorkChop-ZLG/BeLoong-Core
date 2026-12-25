package com.zonlong.beloong.npcstory;

final class FinaleRules {
    private FinaleRules() {}

    static boolean grown(String species, String stage) {
        return "dragonsurvival:aether_dragon".equals(species) && switch (stage) {
            case "dragonsurvival:aether_young", "dragonsurvival:aether_adult",
                 "dragonsurvival:aether_ancient", "dragonsurvival:aether_archean",
                 "dragonsurvival:aether_progenitor" -> true;
            default -> false;
        };
    }

    static boolean canLand(double dx, double height, double dz) {
        return dx * dx + dz * dz <= 4 && height >= -1 && height <= 3;
    }
}
