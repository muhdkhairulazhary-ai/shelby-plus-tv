package dev.shelbyplus.tv;

import android.app.*;
import android.content.*;
import android.os.*;
import android.widget.*;
import java.util.*;

public final class GateActivity extends Activity {
    private String pkg="";private List<Quiz.Question> questions;private int index;private String shown="";
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final Runnable refresh=new Runnable(){public void run(){String reason=Store.get(GateActivity.this).reason(pkg);if(!reason.equals(shown))draw();handler.postDelayed(this,1000);}};
    static void open(Context c,String pkg){c.startActivity(new Intent(c,GateActivity.class).putExtra("package",pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP));}
    @Override public void onCreate(Bundle b){super.onCreate(b);accept(getIntent());}
    @Override protected void onNewIntent(Intent i){super.onNewIntent(i);setIntent(i);accept(i);}
    private void accept(Intent i){pkg=i.getStringExtra("package");if(pkg==null||!Apps.contains(this,pkg)){finish();return;}index=0;questions=Quiz.questions(Store.get(this).profile().optInt("age",7));draw();}
    @Override protected void onResume(){super.onResume();handler.postDelayed(refresh,1000);}
    @Override protected void onPause(){handler.removeCallbacks(refresh);super.onPause();}
    private void draw(){
        Store s=Store.get(this);shown=s.reason(pkg);
        if(shown.isEmpty()&&!s.needsQuiz(pkg)){launch();return;}
        LinearLayout b=Ui.page(this);Ui.title(b,"Shelby+ TV · "+s.profile().optString("name"));
        if(!shown.isEmpty()){
            Ui.title(b,shown);Ui.note(b,"Berehat sekejap. Ibu bapa boleh meluluskan tambahan 15 minit melalui iPhone.");
            Ui.button(b,"Minta tambahan 15 minit",()->{s.ask();Ui.toast(this,"Permintaan dihantar. Ibu bapa boleh semak panel iPhone.");});
            Ui.button(b,"Semak semula",this::draw);
        }else{
            Quiz.Question q=questions.get(index);Ui.note(b,"Kuiz ringkas · "+(index+1)+" / "+questions.size());Ui.title(b,q.text());
            for(int n=0;n<q.answers().length;n++){final int choice=n;Ui.button(b,q.answers()[n],()->{
                if(choice!=q.correct()){Ui.toast(this,"Cuba lagi. Ambil masa untuk fikir.");return;}
                if(++index==questions.size()){s.passes.grant(s.passKey(pkg),SystemClock.elapsedRealtime());launch();}else draw();
            });}
        }
        Ui.button(b,"Kembali ke Home Shelby",()->{startActivity(new Intent(this,MainActivity.class));finish();});
    }
    private void launch(){
        Store s=Store.get(this);if(!s.reason(pkg).isEmpty()){draw();return;}
        if(!Apps.launch(this,pkg))Ui.toast(this,"Aplikasi tidak boleh dibuka");finish();
    }
}
