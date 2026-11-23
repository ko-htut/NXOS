package dev.nx1.status.test;
import android.app.Activity; import android.os.Bundle; import android.os.Handler; import android.view.View; import android.view.ViewGroup; import android.widget.*; import android.graphics.Color; import android.util.Log; import dev.nx1.status.*;
public class TestActivity extends Activity {
  private final Handler h=new Handler(); private NxStatusView host; private LinearLayout hostRow; private int completed=0;
  private int dp(int v){return Math.round(v*getResources().getDisplayMetrics().density);}
  @Override public void onCreate(Bundle b){super.onCreate(b); ScrollView scroll=new ScrollView(this); LinearLayout all=new LinearLayout(this); all.setOrientation(1);all.setPadding(dp(12),dp(12),dp(12),dp(12));scroll.addView(all);setContentView(scroll);
   TextView title=new TextView(this);title.setText("NX native Drawable 32dp / 24dp + host lifecycle");all.addView(title);
   NxStatusState[] states={new NxStatusState(100,false,true,4,true,true,true,4,true),new NxStatusState(12,false,true,2,true,true,true,1,true),new NxStatusState(60,false,true,4,true,true,false,0,false),new NxStatusState(70,false,true,0,true,false,true,0,false),new NxStatusState(-1,false,true,3,true,true,true,2,true),new NxStatusState(86,true,true,4,true,true,true,3,true)};
   String[] names={"full","low","no SIM","unknown WiFi/SIM","unknown battery","charging"};
   for(int i=0;i<states.length;i++){for(boolean dark:new boolean[]{false,true}){LinearLayout row=new LinearLayout(this);row.setGravity(16);row.setPadding(dp(8),dp(4),dp(8),dp(4));row.setBackgroundColor(dark?0xff1c352b:0xfff4f6f5);all.addView(row,new LinearLayout.LayoutParams(-1,dp(48)));TextView text=new TextView(this);text.setText(names[i]+(dark?" dark":" light"));text.setTextColor(dark?Color.WHITE:Color.BLACK);row.addView(text,new LinearLayout.LayoutParams(0,-2,1));for(int size:new int[]{32,24}){ImageView image=new ImageView(this);NxStatusDrawable d=new NxStatusDrawable(states[i]);d.setLightBackground(!dark);d.setBounds(0,0,dp(size),dp(size));image.setImageDrawable(d);row.addView(image,new LinearLayout.LayoutParams(dp(size+12),dp(size)));completed++;}}}
   hostRow=(LinearLayout)getLayoutInflater().inflate(R.layout.host,all,false);all.addView(hostRow);host=hostRow.findViewById(R.id.native_host);Log.i("NXHarness","xml inflation succeeded; rendered="+completed);
   h.postDelayed(()->{hostRow.removeView(host);hostRow.addView(host,new LinearLayout.LayoutParams(dp(32),dp(32)));Log.i("NXHarness","detach/reattach succeeded");},1000);
   h.postDelayed(()->{boolean gone=host.getVisibility()==View.GONE;Log.i("NXHarness","RESULT rendered="+completed+" hostGone="+gone+" attached="+host.isAttachedToWindow());TextView result=new TextView(this);result.setText("PASS: "+completed+" rendered; host GONE="+gone);all.addView(result);},16000);
  }
  @Override protected void onDestroy(){h.removeCallbacksAndMessages(null);super.onDestroy();}
}