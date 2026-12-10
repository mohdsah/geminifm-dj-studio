package android.content;
public class Intent { public static final int FLAG_ACTIVITY_NEW_TASK=268435456, FLAG_ACTIVITY_NO_ANIMATION=65536, FLAG_ACTIVITY_CLEAR_TOP=67108864, FLAG_ACTIVITY_SINGLE_TOP=536870912, FLAG_GRANT_READ_URI_PERMISSION=1, FLAG_GRANT_PERSISTABLE_URI_PERMISSION=64;
 public static final String ACTION_OPEN_DOCUMENT="a", CATEGORY_OPENABLE="c", EXTRA_ALLOW_MULTIPLE="m";
 public String getStringExtra(String k){return null;} public Intent(){} public Intent(String a){} public Intent(Context c, Class<?> k){} public String getAction(){return null;} public Intent setAction(String a){return this;}
 public Intent putExtra(String k,String v){return this;} public Intent putExtra(String k,boolean v){return this;} public Intent addFlags(int f){return this;} public Intent addCategory(String c){return this;} public Intent setType(String t){return this;}
 public ClipData getClipData(){return null;} public android.net.Uri getData(){return null;} }