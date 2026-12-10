package android.app;
import android.content.*; import android.os.IBinder;
public abstract class Service extends ContextWrapper {
  public static final int START_NOT_STICKY=2;
  public void onCreate(){} public final void stopSelf(){} public void onDestroy(){}
  public abstract IBinder onBind(Intent i);
  public int onStartCommand(Intent i,int f,int s){return 0;}
}