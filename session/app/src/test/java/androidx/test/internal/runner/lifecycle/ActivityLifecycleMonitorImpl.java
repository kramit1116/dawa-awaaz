package androidx.test.internal.runner.lifecycle;
import android.app.Activity;
import androidx.test.runner.lifecycle.*;
public class ActivityLifecycleMonitorImpl implements ActivityLifecycleMonitor {
  private final java.util.Map<Activity, Stage> at = new java.util.WeakHashMap<>();
  public Stage getLifecycleStageOf(Activity a) { return at.get(a); }
  public void signalLifecycleChange(Stage s, Activity a) { at.put(a, s); }
}
