package net.skyhawk.client.geo;

/** 마인크래프트와 무관한 작은 3D 벡터 (모델 계산용, 미리보기 도구에서도 그대로 쓴다). */
public final class V3 {
    public final double x, y, z;

    public static final V3 ZERO = new V3(0, 0, 0);
    public static final V3 X = new V3(1, 0, 0), Y = new V3(0, 1, 0), Z = new V3(0, 0, 1);

    public V3(double x, double y, double z) {
        this.x = x;
        this.y = y;
        this.z = z;
    }

    public static V3 of(double x, double y, double z) {
        return new V3(x, y, z);
    }

    public V3 add(V3 o) { return new V3(x + o.x, y + o.y, z + o.z); }
    public V3 add(double a, double b, double c) { return new V3(x + a, y + b, z + c); }
    public V3 sub(V3 o) { return new V3(x - o.x, y - o.y, z - o.z); }
    public V3 mul(double k) { return new V3(x * k, y * k, z * k); }
    public double dot(V3 o) { return x * o.x + y * o.y + z * o.z; }
    public V3 cross(V3 o) { return new V3(y * o.z - z * o.y, z * o.x - x * o.z, x * o.y - y * o.x); }
    public double len() { return Math.sqrt(x * x + y * y + z * z); }

    public V3 norm() {
        double l = len();
        return l < 1.0E-12 ? this : mul(1 / l);
    }

    public V3 lerp(V3 o, double t) {
        return new V3(x + (o.x - x) * t, y + (o.y - y) * t, z + (o.z - z) * t);
    }

    /** a 와 b 를 (cos t, sin t) 로 섞는다: 같은 평면 안에서 a 를 b 쪽으로 t 라디안 돌린 방향 */
    public static V3 rot(V3 a, V3 b, double t) {
        double c = Math.cos(t), s = Math.sin(t);
        return new V3(a.x * c + b.x * s, a.y * c + b.y * s, a.z * c + b.z * s);
    }

    /** 단위 축 k 둘레로 a 라디안 회전 (로드리게스) */
    public V3 rotAround(V3 k, double a) {
        double c = Math.cos(a), s = Math.sin(a);
        V3 kxv = k.cross(this);
        return this.mul(c).add(kxv.mul(s)).add(k.mul(k.dot(this) * (1 - c)));
    }

    /** 이 벡터에 수직인 단위 벡터 하나 */
    public V3 perp() {
        V3 ref = Math.abs(y) < 0.9 ? Y : X;
        return cross(ref).norm();
    }
}
