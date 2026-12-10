package androidx.appcompat.app;
public class AppCompatActivity extends android.app.Activity implements androidx.lifecycle.LifecycleOwner {
 public <I,O> androidx.activity.result.ActivityResultLauncher<I> registerForActivityResult(androidx.activity.result.contract.ActivityResultContract<I,O> c, androidx.activity.result.ActivityResultCallback<O> cb){return null;}
 public androidx.activity.OnBackPressedDispatcher getOnBackPressedDispatcher(){return null;} }