package androidx.core.view; public class WindowInsetsCompat{ public static final WindowInsetsCompat CONSUMED=new WindowInsetsCompat();
 public static final class Type{ public static int systemBars(){return 1;} public static int displayCutout(){return 2;} public static int ime(){return 4;} }
 public androidx.core.graphics.Insets getInsets(int t){return null;} }