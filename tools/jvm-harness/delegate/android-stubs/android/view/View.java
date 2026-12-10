package android.view;
public class View { public static final int GONE=8,VISIBLE=0;
 public interface OnClickListener{ void onClick(View v); }
 public interface OnTouchListener{ boolean onTouch(View v, MotionEvent e); }
 public void setOnClickListener(OnClickListener l){} public void setOnTouchListener(OnTouchListener l){} public void setVisibility(int v){} public void setEnabled(boolean b){} public void setSelected(boolean b){}
 public void setBackgroundResource(int r){} public void setPadding(int l,int t,int r,int b){} public <T extends View> T findViewById(int id){return null;} public ViewParent getParent(){return null;} public android.content.Context getContext(){return null;} }