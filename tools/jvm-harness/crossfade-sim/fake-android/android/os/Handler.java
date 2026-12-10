package android.os; import java.util.concurrent.*;
public class Handler { public static final ExecutorService MAIN = Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"fake-main"); t.setDaemon(true); return t;});
 public Handler(Looper l){} public boolean post(Runnable r){ MAIN.execute(r); return true; } public boolean postDelayed(Runnable r,long d){return true;} public void removeCallbacks(Runnable r){} }
