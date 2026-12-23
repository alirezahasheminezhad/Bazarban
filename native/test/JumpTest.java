import ir.bazarban.app.Jump;

public class JumpTest {
    static void eq(double want, double got) {
        if (Math.abs(want - got) > 1e-6) throw new AssertionError(want + " != " + got);
    }
    public static void main(String[] args) {
        eq(0, Jump.check(0, 100, 1));      // هنوز مبنایی نیست
        eq(0, Jump.check(100, 0, 1));      // قیمت خالی اعلان نمی‌دهد
        eq(0, Jump.check(100, 100.5, 1));  // کمتر از آستانه
        eq(1, Jump.check(100, 101, 1));
        eq(-5, Jump.check(100, 95, 2));
    }
}
