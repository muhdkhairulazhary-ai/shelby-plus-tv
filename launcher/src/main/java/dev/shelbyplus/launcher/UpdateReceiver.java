package dev.shelbyplus.launcher;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.widget.Toast;

/** Result of an update install session (private; only the system installer calls back here). */
public final class UpdateReceiver extends BroadcastReceiver {
    static final String ACTION="dev.shelbyplus.launcher.UPDATE_STATUS";
    @Override public void onReceive(Context context,Intent intent){
        if(intent==null||!ACTION.equals(intent.getAction()))return;
        int status=intent.getIntExtra(PackageInstaller.EXTRA_STATUS,PackageInstaller.STATUS_FAILURE);
        if(status==PackageInstaller.STATUS_PENDING_USER_ACTION){
            Intent confirm=intent.getParcelableExtra(Intent.EXTRA_INTENT);
            if(confirm!=null)try{context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));}catch(RuntimeException e){Toast.makeText(context,"Pengesahan pemasangan tidak dapat dibuka",Toast.LENGTH_LONG).show();}
        }else if(status!=PackageInstaller.STATUS_SUCCESS){
            String message=intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
            Toast.makeText(context,"Kemas kini tidak dipasang"+(message==null?"":": "+message),Toast.LENGTH_LONG).show();
        }
    }
}
