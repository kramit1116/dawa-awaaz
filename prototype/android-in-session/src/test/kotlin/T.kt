import android.app.AlarmManager; import android.graphics.*; import org.junit.*; import org.junit.runner.RunWith; import org.robolectric.*; import org.robolectric.annotation.*; import java.io.*
@RunWith(RobolectricTestRunner::class) @Config(sdk=[35], manifest=Config.NONE) @GraphicsMode(GraphicsMode.Mode.NATIVE)
class T { @Test fun draws(){ val app=RuntimeEnvironment.getApplication(); arm(app, 123456789L)
 val am=Shadows.shadowOf(app.getSystemService(AlarmManager::class.java)); println("ALARM "+am.nextScheduledAlarm?.triggerAtTime)
 val v=PacketView(app); v.measure(720,1440); v.layout(0,0,720,1440); val b=Bitmap.createBitmap(720,1440,Bitmap.Config.ARGB_8888); v.draw(Canvas(b)); FileOutputStream("/tmp/rob.png").use{b.compress(Bitmap.CompressFormat.PNG,90,it)}; val act=Robolectric.buildActivity(RingActivity::class.java).setup().get(); println("ACT "+act.window.attributes.flags); println("PNG "+File("/tmp/rob.png").length()) } }
