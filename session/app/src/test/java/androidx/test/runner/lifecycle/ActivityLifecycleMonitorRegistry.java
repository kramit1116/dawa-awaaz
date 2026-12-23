package androidx.test.runner.lifecycle;

public final class ActivityLifecycleMonitorRegistry {
  private static ActivityLifecycleMonitor it;
  public static ActivityLifecycleMonitor getInstance() { return it; }
  public static void registerInstance(ActivityLifecycleMonitor m) { it = m; }
}
