package androidx.test.runner.lifecycle;

public final class ApplicationLifecycleMonitorRegistry {
  private static ApplicationLifecycleMonitor it;
  public static ApplicationLifecycleMonitor getInstance() { return it; }
  public static void registerInstance(ApplicationLifecycleMonitor m) { it = m; }
}
