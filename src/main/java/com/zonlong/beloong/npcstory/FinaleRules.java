package com.zonlong.beloong.npcstory;

final class FinaleRules {
    private FinaleRules() {}

    static boolean canLand(double dx, double height, double dz) {
        return dx * dx + dz * dz <= 4 && height >= -1 && height <= 3;
    }
}
