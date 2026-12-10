package `in`.bwrcart.nativeapp
import android.app.*
import android.content.Context
import android.content.Intent
import android.os.Build
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
internal fun setupPush(context:Context){
 if(BuildConfig.ROLE!="customer")return
 if(FirebaseApp.getApps(context).isEmpty())FirebaseApp.initializeApp(context,FirebaseOptions.Builder().setApplicationId("1:949235252484:android:394a2f552939d8a58a2451").setApiKey("AIzaSyBSyVTFe_q36PrvVNxmTG4dvXwKCOrPWUE").setProjectId("bwrcart-a6de6").setGcmSenderId("949235252484").build())
 if(Build.VERSION.SDK_INT>=26)context.getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel("orders","Order updates",NotificationManager.IMPORTANCE_HIGH))
}
class CustomerPush:FirebaseMessagingService(){
 override fun onMessageReceived(message:RemoteMessage){
 setupPush(this)
 val intent=PendingIntent.getActivity(this,0,Intent(this,MainActivity::class.java),PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
 val builder=if(Build.VERSION.SDK_INT>=26)Notification.Builder(this,"orders")else Notification.Builder(this)
 val n=builder.setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle(message.notification?.title?:"BwrCart").setContentText(message.notification?.body?:"Order update").setContentIntent(intent).setAutoCancel(true).build()
 if(Build.VERSION.SDK_INT<33||checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)==android.content.pm.PackageManager.PERMISSION_GRANTED)getSystemService(NotificationManager::class.java).notify(System.currentTimeMillis().toInt(),n)
 }
}
