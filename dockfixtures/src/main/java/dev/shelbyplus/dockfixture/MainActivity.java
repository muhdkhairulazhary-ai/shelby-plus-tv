package dev.shelbyplus.dockfixture;
public final class MainActivity extends android.app.Activity {
    @Override public void onCreate(android.os.Bundle state){super.onCreate(state);android.widget.TextView text=new android.widget.TextView(this);text.setText("Ujian navigasi dock — emulator sahaja\n"+getPackageName());text.setTextSize(28);text.setGravity(android.view.Gravity.CENTER);setContentView(text);}
}
