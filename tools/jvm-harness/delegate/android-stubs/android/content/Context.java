package android.content;
public class Context {
  public static final String POWER_SERVICE="power", WIFI_SERVICE="wifi"; public static final String AUDIO_SERVICE="audio";
  public static final int MODE_PRIVATE=0; public static final int BIND_AUTO_CREATE=1;
  public Context getApplicationContext(){return this;} public android.content.res.Resources getResources(){return null;} public ContentResolver getContentResolver(){return null;} public String getPackageName(){return "x";}
  public String getString(int id){return "";}
  public String getString(int id, Object... a){return "";}
  public Object getSystemService(String n){return null;}
  public <T> T getSystemService(Class<T> c){return null;}
  public SharedPreferences getSharedPreferences(String n,int m){return null;}
  public int getColor(int id){return 0;}
  public java.io.File getFilesDir(){return null;}
  public android.content.ComponentName startForegroundService(Intent i){return null;}
  public boolean bindService(Intent i, ServiceConnection c, int f){return true;}
  public void unbindService(ServiceConnection c){}
  public void startActivity(Intent i){}
}