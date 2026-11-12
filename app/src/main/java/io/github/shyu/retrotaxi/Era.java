package io.github.shyu.retrotaxi;

enum Era {
    NINETIES("1990", "월드컵 에디션", "VFD SEGMENT / 90", 0xffbbd9d4, 0xffefa64a,
        0xff212a3e, 0xff10151f, 0xff46516c, 0xff15191f,
        new int[]{0xffb6bdd5, 0xffa4c8dd, 0xffe7c68e, 0xffcfabc8, 0xffe5c56e}),
    NOUGHTS("2000", "프로 시리즈", "VFD PRO / 02", 0xff7deaff, 0xff51d4d0,
        0xffb9bbb9, 0xff727d80, 0xffe0e0d7, 0xff101c22,
        new int[]{0xffed927a, 0xffbdc472, 0xffe4c46e, 0xffb7bd6f, 0xffdf8c7b}),
    TENS("2010", "컬러 디지털", "LCD COLOR / 10", 0xffb8dfff, 0xff84f3a8,
        0xff393f44, 0xff171c21, 0xff58626a, 0xff101922,
        new int[]{0xffdfe7f0, 0xffaac5f5, 0xfff1a0b6, 0xfff1d165, 0xffbce493});

    final String year, name, model;
    final int digits, accent, shellTop, shellBottom, trim, glass, keys[];

    Era(String year, String name, String model, int digits, int accent, int shellTop,
        int shellBottom, int trim, int glass, int[] keys) {
        this.year = year; this.name = name; this.model = model;
        this.digits = digits; this.accent = accent; this.shellTop = shellTop;
        this.shellBottom = shellBottom; this.trim = trim; this.glass = glass; this.keys = keys;
    }
}
