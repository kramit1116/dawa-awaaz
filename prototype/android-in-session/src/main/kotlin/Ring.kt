import android.app.*; import android.content.*; import android.graphics.*; import android.media.*; import android.os.*; import android.view.*
class PacketView(c: Context): View(c){ override fun onDraw(k: Canvas){ k.drawColor(Color.rgb(20,60,70)); val p=Paint().apply{color=Color.WHITE;textSize=60f;isAntiAlias=true}; k.drawText("दादी, सफ़ेद वाली", 40f, 200f, p); k.drawCircle(200f,400f,90f,p)} }
class RingActivity: Activity(){ override fun onCreate(b: Bundle?){ super.onCreate(b); setShowWhenLocked(true); setTurnScreenOn(true); setContentView(PacketView(this)) } }
fun arm(c: Context, at: Long){ val am=c.getSystemService(AlarmManager::class.java); val i=PendingIntent.getActivity(c,1,Intent(c,RingActivity::class.java),PendingIntent.FLAG_IMMUTABLE); am.setAlarmClock(AlarmManager.AlarmClockInfo(at,i),i) }
fun fsi(n: NotificationManager)= n.canUseFullScreenIntent()
