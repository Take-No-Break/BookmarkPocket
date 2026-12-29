package dev.eric.bookmarks;

import android.app.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.view.*;
import android.widget.*;

abstract class Screen extends Activity {
    static final int INK=0xff152945, MUTED=0xff506481, BLUE=0xff205eca, LIGHT=0xffe9f0ff, WHITE=Color.WHITE;
    int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    GradientDrawable box(int color,int radius){
        GradientDrawable d=new GradientDrawable(); d.setColor(color); d.setCornerRadius(dp(radius)); return d;
    }
    LinearLayout stack(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    LinearLayout row(LinearLayout p){LinearLayout r=new LinearLayout(this); r.setGravity(Gravity.CENTER_VERTICAL);p.addView(r,-1,-2);return r;}
    void flex(View v,int margin){
        LinearLayout.LayoutParams l=new LinearLayout.LayoutParams(0,-2,1);
        l.setMarginStart(dp(margin));v.setLayoutParams(l);
    }
    void gap(LinearLayout p,int h){p.addView(new Space(this),-1,dp(h));}
    TextView text(LinearLayout p,String s,int size,int color,boolean bold){
        TextView t=new TextView(this); t.setText(s); t.setTextSize(size); t.setTextColor(color);
        t.setLineSpacing(dp(2),1);
        if(bold)t.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        p.addView(t,-1,-2);return t;
    }
    Button button(LinearLayout p,String label,boolean primary,View.OnClickListener click){
        Button b=new Button(this);b.setText(label);b.setTextSize(15);b.setAllCaps(false);
        b.setTextColor(primary?WHITE:BLUE); b.setBackground(box(primary?BLUE:LIGHT,13));
        b.setPadding(dp(10),dp(10),dp(10),dp(10));b.setMinHeight(dp(48));
        b.setOnClickListener(click);p.addView(b,-1,-2);return b;
    }
    void showRoot(View v){
        if(Build.VERSION.SDK_INT>=30){
            getWindow().setDecorFitsSystemWindows(false);
            v.setOnApplyWindowInsetsListener((view,insets)->{
                Insets i=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
                view.setPadding(i.left,i.top,i.right,i.bottom);return WindowInsets.CONSUMED;
            });
        }
        setContentView(v);
    }
}
