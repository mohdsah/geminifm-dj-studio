package android.widget; public class SeekBar extends ProgressBar{
 public interface OnSeekBarChangeListener{ void onProgressChanged(SeekBar s,int p,boolean u); void onStartTrackingTouch(SeekBar s); void onStopTrackingTouch(SeekBar s);}
 public void setOnSeekBarChangeListener(OnSeekBarChangeListener l){} }