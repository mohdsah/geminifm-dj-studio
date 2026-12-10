package androidx.core.app;
import android.app.*; import android.content.Context;
public class NotificationCompat{
  public static final String CATEGORY_TRANSPORT="t",CATEGORY_SERVICE="s", CATEGORY_ERROR="e"; public static final int PRIORITY_HIGH=1; public static final int VISIBILITY_PUBLIC=1;
  public static class Style{}
  public static class BigTextStyle extends Style{ public BigTextStyle bigText(CharSequence c){return this;} }
  public static class Builder{ public Builder(Context c,String ch){}
    public Builder setSmallIcon(int i){return this;} public Builder setContentTitle(CharSequence s){return this;} public Builder setContentText(CharSequence s){return this;}
    public Builder setStyle(Style s){return this;} public Builder setContentIntent(PendingIntent p){return this;} public Builder setOngoing(boolean b){return this;}
    public Builder setOnlyAlertOnce(boolean b){return this;} public Builder setSilent(boolean b){return this;} public Builder setCategory(String s){return this;}
    public Builder setVisibility(int v){return this;} public Builder setSubText(CharSequence s){return this;} public Builder setShowWhen(boolean b){return this;}
    public Builder setAutoCancel(boolean b){return this;} public Builder setPriority(int p){return this;} public Builder setUsesChronometer(boolean b){return this;} public Builder setWhen(long w){return this;}
    public Builder addAction(int i,CharSequence t,PendingIntent p){return this;} public Notification build(){return null;} } }