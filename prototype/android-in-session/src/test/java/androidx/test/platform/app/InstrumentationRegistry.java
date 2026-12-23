package androidx.test.platform.app;
import android.app.Instrumentation;
import android.os.Bundle;
public final class InstrumentationRegistry {
  private static Instrumentation it; private static Bundle args;
  public static Instrumentation getInstrumentation() { if (it == null) throw new IllegalStateException("no instrumentation"); return it; }
  public static Bundle getArguments() { return args; }
  public static void registerInstance(Instrumentation i, Bundle b) { it = i; args = b; }
}
