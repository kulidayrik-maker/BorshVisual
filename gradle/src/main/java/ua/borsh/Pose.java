package ua.borsh;

/**
 * Позы тела для анимаций. Чистая математика без Minecraft: углы в радианах, сдвиги в пикселях модели.
 * Руки: pitch < 0 — вперёд/вверх, roll правой руки > 0 — в сторону/вверх (у левой знак обратный).
 * Голова — добавка к обычному повороту, остальное задаёт позу целиком.
 */
public final class Pose {
    public float hp, hy, hr;
    public float bp, by, br;
    public float rap, ray, rar, lap, lay, lar;
    public float rlp, rly, rlr, llp, lly, llr;
    public float ux, uy;    // сдвиг верха: голова, торс, руки
    public float lx, ly;    // сдвиг ног

    public static final int COUNT = 10;

    public void reset() {
        hp = hy = hr = bp = by = br = 0;
        rap = ray = rar = lap = lay = lar = 0;
        rlp = rly = rlr = llp = lly = llr = 0;
        ux = uy = lx = ly = 0;
    }

    /** Наклон торса вокруг бёдер: поворачивает тело и подтягивает к нему голову и плечи. */
    private void lean(float r) {
        br = r;
        ux += 12f * (float) Math.sin(r);
        uy += 12f - 12f * (float) Math.cos(r);
    }

    private static float sin(double x) { return (float) Math.sin(x); }
    private static float lerp(float a, float b, float t) { return a + (b - a) * t; }
    private static float clamp(float v, float lo, float hi) { return Math.max(lo, Math.min(hi, v)); }
    private static float smooth(float x) { x = clamp(x, 0f, 1f); return x * x * (3f - 2f * x); }

    public void fill(int type, float t) {
        reset();
        switch (type) {
            case 0 -> wave(t);
            case 1 -> shuffle(t);
            case 2 -> disco(t);
            case 3 -> cheer(t);
            case 4 -> robot(t);
            case 5 -> floss(t);
            case 100 -> guitarist(t);
            case 101 -> concertDancer(t);
            case 6 -> heart(t);
            case 7 -> bow(t);
            case 8 -> rock(t);
            case 9 -> salute(t);
            default -> { }
        }
    }

    /** Машет правой рукой, голова чуть качается. */
    private void wave(float t) {
        rap = -0.25f;
        rar = 2.55f + 0.38f * sin(t * 12);
        lap = 0.05f * sin(t * 2);
        lar = -0.12f;
        hr = 0.10f * sin(t * 2);
        rlr = 0.05f;
        llr = -0.05f;
        lean(0.04f * sin(t * 2));
    }

    /** Притопывает на месте: ноги по очереди, руки качаются перед грудью. */
    private void shuffle(float t) {
        float w = t * 8f, a = sin(w);
        rlp = -0.9f * Math.max(0f, a);
        llp = -0.9f * Math.max(0f, -a);
        rlr = 0.10f + 0.20f * Math.max(0f, a);
        llr = -0.10f - 0.20f * Math.max(0f, -a);
        rap = -1.15f + 0.65f * a;
        lap = -1.15f - 0.65f * a;
        rar = 0.30f;
        lar = -0.30f;
        hp = 0.12f * sin(2 * w);
        lean(0.07f * a);
        uy -= Math.abs(a);
        ly -= Math.abs(a);
    }

    /** Поза «диско»: рука вверх по диагонали, вторая на поясе, бёдра в такт. */
    private void disco(float t) {
        float w = t * 4f, k = clamp(3f * sin(w), -1f, 1f), p = (k + 1f) / 2f, q = 1f - p;
        rar = lerp(0.5f, 2.55f, p) + 0.10f * sin(t * 16) * p;
        lar = -(lerp(0.5f, 2.55f, q) + 0.10f * sin(t * 16) * q);
        rap = -0.35f * p;
        lap = -0.35f * q;
        rlr = 0.15f + 0.10f * Math.max(0f, k);
        llr = -(0.15f + 0.10f * Math.max(0f, -k));
        rlp = -0.45f * q;
        llp = -0.45f * p;
        hr = -0.12f * k;
        hy = 0.25f * k;
        lean(0.09f * k);
        lx = -1.5f * k;
        float bounce = Math.abs(sin(w * 2));
        uy -= 0.6f * bounce;
        ly -= 0.6f * bounce;
    }

    /** Прыгает с поднятыми руками. */
    private void cheer(float t) {
        float hop = Math.abs(sin(t * 4.5f));
        rap = lap = -0.15f;
        rar = 2.85f + 0.30f * sin(t * 14);
        lar = -(2.85f + 0.30f * sin(t * 14 + Math.PI));
        rlp = llp = -0.5f * hop;
        rlr = 0.18f * hop;
        llr = -0.18f * hop;
        hp = -0.2f;
        lean(0.05f * sin(t * 4.5f));
        uy -= 3f * hop;
        ly -= 3f * hop;
    }

    private static final float[][] ROBOT = {
        // rap, rar, lap, lar, rlp, llp, hy
        {-1.57f, 0.00f, 0.00f, -0.10f, -0.55f, 0.00f, 0.45f},
        {0.00f, 1.57f, -1.57f, 0.00f, 0.00f, -0.55f, -0.45f},
        {-1.57f, 0.05f, -1.57f, -0.05f, -0.55f, 0.00f, 0.45f},
        {0.00f, 0.10f, 0.00f, -1.57f, 0.00f, -0.55f, -0.45f}};

    /** Робот: резкие повороты на прямые углы, шаги на месте. */
    private void robot(float t) {
        float s = t / 0.45f;
        int i = (int) Math.floor(s);
        float e = smooth((s - i) / 0.2f);
        float[] a = ROBOT[Math.floorMod(i - 1, 4)], b = ROBOT[Math.floorMod(i, 4)];
        rap = lerp(a[0], b[0], e);
        rar = lerp(a[1], b[1], e);
        lap = lerp(a[2], b[2], e);
        lar = lerp(a[3], b[3], e);
        rlp = lerp(a[4], b[4], e);
        llp = lerp(a[5], b[5], e);
        hy = lerp(a[6], b[6], e);
    }

    /** Концерт, роль 1: играет на гитаре (гитару рисует WorldVisuals). */
    private void guitarist(float t) {
        rap = -0.85f + 0.22f * sin(t * 13);
        rar = -0.25f;
        lap = -1.05f; lar = -0.55f;
        hp = 0.10f * sin(t * 4); hr = 0.06f * sin(t * 2);
        rlp = -0.12f * Math.max(0f, sin(t * 6)); rlr = 0.12f; llr = -0.12f;
        lean(-0.04f);
    }

    /** Концерт, роль 2: танцует перед гитаристом. */
    private void concertDancer(float t) {
        float h = Math.abs(sin(t * 5));
        rar = 2.4f + 0.4f * sin(t * 7); lar = -(2.4f + 0.4f * sin(t * 7 + Math.PI));
        rap = lap = -0.1f;
        hp = 0.35f * sin(t * 10);
        rlp = -0.5f * Math.max(0f, sin(t * 5)); llp = -0.5f * Math.max(0f, -sin(t * 5));
        lean(0.08f * sin(t * 2.5f));
        uy -= 1.6f * h; ly -= 1.6f * h;
    }

    /** Флосс: руки качаются из стороны в сторону, бёдра — в обратную. */
    private void floss(float t) {
        float w = t * 7f, s = sin(w);
        rap = lap = -0.55f;
        ray = lay = 0.95f * s;
        rar = 0.15f;
        lar = -0.15f;
        lean(-0.06f * s);
        lx = 3.0f * s;                  // бёдра уходят в сторону, противоположную рукам
        rlr = llr = 0.25f * s;          // а стопы остаются на месте
        hr = 0.08f * s;
        uy += 0.5f * sin(2 * w);
        ly += 0.5f * sin(2 * w);
    }
    /** Руки складываются перед грудью в жест-сердце. */
    private void heart(float t) {
        float pulse = 1f + .07f * sin(t * 7f);
        rap = -.88f; lap = -.88f;
        rar = 1.12f * pulse; lar = -1.12f * pulse;
        ray = -.20f; lay = .20f;
        rlr = -.42f; llr = .42f;
        hp = -.08f; hy = .04f * sin(t * 2f);
        lean(.025f * sin(t * 3f));
    }

    /** Короткий вежливый поклон с плавным возвратом. */
    private void bow(float t) {
        float phase = Math.floorMod((int)(t * 2.4f), 3);
        float local = (t * 2.4f) % 1f;
        float dip = phase == 1 ? smooth(local) : phase == 2 ? 1f - smooth(local) : 0f;
        lean(.42f * dip);
        hp = .14f * dip;
        rap = -.12f - .22f * dip; lap = -.12f - .22f * dip;
        rar = .08f; lar = -.08f;
        rlp = .16f * dip; llp = .16f * dip;
    }

    /** Рок-жест: одна рука поднята, корпус слегка качается. */
    private void rock(float t) {
        float sway = sin(t * 5.2f);
        rap = -.25f; lap = -.38f;
        rar = 2.65f + .12f * sin(t * 8f);
        lar = -.62f;
        rlr = .18f; llr = -.16f;
        hy = .12f * sway; hr = -.08f * sway;
        lean(.06f * sway);
        lx = .7f * sway;
    }

    /** Салютует правой рукой, голова поворачивается к зрителю. */
    private void salute(float t) {
        float wave = sin(t * 10f);
        rap = -.95f; rar = 2.25f + .18f * wave; ray = -.12f;
        lap = .10f; lar = -.12f;
        hy = .10f * sin(t * 2f); hp = -.06f;
        lean(.025f * sin(t * 3f));
    }

}
