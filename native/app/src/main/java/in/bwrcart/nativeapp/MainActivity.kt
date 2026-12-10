package `in`.bwrcart.nativeapp
import android.os.Bundle
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.draw.scale
import androidx.compose.ui.viewinterop.AndroidView
import org.osmdroid.views.MapView
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.overlay.Marker
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.views.overlay.MapEventsOverlay
import com.google.firebase.messaging.FirebaseMessaging
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import android.graphics.BitmapFactory
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.spec.GCMParameterSpec
import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.location.Location
import android.location.Geocoder
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import android.os.Looper
import android.location.LocationListener
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.Alignment
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import org.json.*
import java.net.HttpURLConnection
import java.net.URL

private const val ROOT="https://drvnmwrgioobwhtcsccx.supabase.co"
private const val KEY="sb_publishable_WChyPSv-EZQ2nj_Pxkw5iA_1eKua0sy"
private suspend fun api(path:String, token:String="", body:JSONObject?=null):String=withContext(Dispatchers.IO){
 val c=URL(ROOT+path).openConnection() as HttpURLConnection
 try {c.connectTimeout=15000;c.readTimeout=15000;c.setRequestProperty("apikey",KEY);if(token.isNotEmpty())c.setRequestProperty("Authorization","Bearer "+token)
 if(body!=null){c.requestMethod="POST";c.doOutput=true;c.setRequestProperty("Content-Type","application/json");c.outputStream.use{it.write(body.toString().toByteArray())}}
 val code=c.responseCode;val result=(if(code in 200..299)c.inputStream else c.errorStream)?.bufferedReader()?.use{it.readText()}.orEmpty()
 if(code !in 200..299)throw Exception(runCatching{JSONObject(result).optString("message","Request failed: "+code)}.getOrDefault("Request failed: "+code));result
 }finally{c.disconnect()}
}
@Suppress("MissingPermission")
private suspend fun locate(context:Context):Location=withTimeout(30000){
 suspendCancellableCoroutine { cont ->
 val manager=context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
 val provider=if(manager.isProviderEnabled(LocationManager.GPS_PROVIDER)) LocationManager.GPS_PROVIDER else LocationManager.NETWORK_PROVIDER
 val listener=object:LocationListener{override fun onLocationChanged(location:Location){manager.removeUpdates(this);if(cont.isActive)cont.resume(location)};override fun onProviderEnabled(provider:String){};override fun onProviderDisabled(provider:String){};override fun onStatusChanged(provider:String?,status:Int,extras:Bundle?){}}
 cont.invokeOnCancellation{manager.removeUpdates(listener)}
 manager.requestSingleUpdate(provider,listener,Looper.getMainLooper())
 }
}
private fun sessionKey():javax.crypto.SecretKey {
 val ks=KeyStore.getInstance("AndroidKeyStore").apply{load(null)}
 return (ks.getKey("bwr_session",null) as? javax.crypto.SecretKey) ?: KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore").apply{init(KeyGenParameterSpec.Builder("bwr_session",KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())}.generateKey()
}
private fun seal(s:String):String {val c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.ENCRYPT_MODE,sessionKey());return Base64.encodeToString(c.iv+c.doFinal(s.toByteArray()),Base64.NO_WRAP)}
private fun unseal(s:String):String {val b=Base64.decode(s,Base64.NO_WRAP);val c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.DECRYPT_MODE,sessionKey(),GCMParameterSpec(128,b.copyOfRange(0,12)));return String(c.doFinal(b.copyOfRange(12,b.size)))}
@Composable private fun CatalogPhoto(url:String,category:String){
 val bitmap by produceState<android.graphics.Bitmap?>(null,url){value=null;if(url.startsWith("https://"))value=withContext(Dispatchers.IO){runCatching{val conn=URL(url).openConnection() as HttpURLConnection;try{conn.connectTimeout=8000;conn.readTimeout=8000;conn.inputStream.use{BitmapFactory.decodeStream(it)}}finally{conn.disconnect()}}.getOrNull()}}
 Box(Modifier.fillMaxWidth().height(126.dp).clip(RoundedCornerShape(18.dp)).background(Color(0xFFFFE8E9)),contentAlignment=Alignment.Center){val b=bitmap;if(b!=null)Image(b.asImageBitmap(),null,Modifier.fillMaxSize(),contentScale=ContentScale.Crop)else Text(if(category.contains("grocery",true))"🛒" else if(category.contains("sweet",true))"🍬" else "🍽",fontSize=48.sp)}
}
@Composable private fun NativeMap(lat:Double,lng:Double,select:((Double,Double)->Unit)?=null){
 val context=LocalContext.current
 val callback by rememberUpdatedState(select)
 val map=remember{org.osmdroid.config.Configuration.getInstance().userAgentValue=context.packageName;MapView(context).apply{setMultiTouchControls(true);controller.setZoom(16.0);overlays.add(MapEventsOverlay(object:MapEventsReceiver{override fun singleTapConfirmedHelper(p:GeoPoint):Boolean{callback?.invoke(p.latitude,p.longitude);return callback!=null};override fun longPressHelper(p:GeoPoint)=singleTapConfirmedHelper(p)}))}}
 val marker=remember{Marker(map).apply{setAnchor(Marker.ANCHOR_CENTER,Marker.ANCHOR_BOTTOM);map.overlays.add(this)}}
 LaunchedEffect(lat,lng){val point=GeoPoint(lat,lng);marker.position=point;map.controller.setCenter(point);map.invalidate()}
 DisposableEffect(map){map.onResume();onDispose{map.onPause();map.onDetach()}}
 AndroidView(factory={map},modifier=Modifier.fillMaxWidth().height(220.dp))
}
private fun rows(s:String):List<JSONObject>{val a=JSONArray(s);return (0 until a.length()).map{a.getJSONObject(it)}}
class MainActivity:ComponentActivity(){
 override fun onCreate(savedInstanceState:Bundle?){super.onCreate(savedInstanceState);setupPush(this);setContent{MaterialTheme(colorScheme=lightColorScheme(primary=Color(0xFFE23744),background=Color.White,surface=Color.White,surfaceVariant=Color(0xFFF5F5F5),secondaryContainer=Color(0xFFFFE5E7),onSecondaryContainer=Color(0xFFB51F32))){NativeSplash()}}}
}
@Composable private fun NativeSplash(){
 var ready by remember{mutableStateOf(false)}
 var grow by remember{mutableStateOf(false)}
 val scale by animateFloatAsState(if(grow)1f else .65f,tween(650),label="logo")
 LaunchedEffect(Unit){grow=true;delay(850);ready=true}
 if(ready)Screen()else Box(Modifier.fillMaxSize().background(Color(0xFFD52D46)),contentAlignment=Alignment.Center){Column(horizontalAlignment=Alignment.CenterHorizontally){Image(painterResource(R.drawable.logo),null,Modifier.size(110.dp).scale(scale));Text("BwrCart",color=Color.White,fontSize=34.sp,fontWeight=FontWeight.Bold);Text("Your town. Your favourites.",color=Color.White)}}
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun Screen(){
 val role=BuildConfig.ROLE
 val context=LocalContext.current
 val prefs=remember{context.getSharedPreferences("bwrcart_customer",Context.MODE_PRIVATE)}
 var signup by remember{mutableStateOf(false)};var name by remember{mutableStateOf("")};var phone by remember{mutableStateOf("")};var notice by remember{mutableStateOf("")}
 var token by remember{mutableStateOf("")};var email by remember{mutableStateOf("")};var password by remember{mutableStateOf("")};var error by remember{mutableStateOf("")};var busy by remember{mutableStateOf(false)};var data by remember{mutableStateOf(emptyList<JSONObject>())};var tab by remember{mutableStateOf(if(role=="customer")"Shops" else "Orders")};var query by remember{mutableStateOf("")};val scope=rememberCoroutineScope()
 var pushToken by remember{mutableStateOf("")};var savedAddresses by remember{mutableStateOf(emptyList<JSONObject>())};var tracking by remember{mutableStateOf<Long?>(null)};var riderPosition by remember{mutableStateOf<JSONObject?>(null)}
 var account by remember{mutableStateOf("")};var refreshSecret by remember{mutableStateOf("")};var category by remember{mutableStateOf("All")};var sort by remember{mutableStateOf("Recommended")}
 val basket=remember{mutableStateListOf<JSONObject>()};var address by remember{mutableStateOf(prefs.getString("address","").orEmpty())};var shopId by remember{mutableStateOf("")}
 var location by remember{mutableStateOf<Location?>(null)};var fee by remember{mutableStateOf(0.0)};var pin by remember{mutableStateOf(prefs.getString("pin","").orEmpty())};var confirmed by remember{mutableStateOf("")}
 suspend fun refresh(){if(tab=="Profile")return;if(tab=="Cart"||tab=="Checkout"){fee=rows(api("/rest/v1/settings?select=delivery_fee&id=eq.1",token)).firstOrNull()?.optDouble("delivery_fee",0.0)?:0.0;return;}
 val path=when(tab){"Shops"->"/rest/v1/shops?select=id,name,category,address,image_url&active=eq.true";"Products"->"/rest/v1/products?select=id,name,price,description,category,image_url&available=eq.true"+(if(shopId.isNotEmpty())"&shop_id=eq."+shopId else "");"Riders"->"/rest/v1/profiles?select=id,name,phone&role=eq.rider";"Earnings"->"/rest/v1/orders?select=id,status,total,rider_fee&status=eq.delivered";else->"/rest/v1/orders?select=id,status,total,customer_name,address,created_at&order=id.desc"};data=rows(api(path,token))}
 fun work(block:suspend ()->Unit){if(busy)return;busy=true;error="";scope.launch{try{block()}catch(e:Exception){error=e.message?:"Request failed"}finally{busy=false}}}
 suspend fun adopt(auth:JSONObject){val t=auth.getString("access_token");val u=auth.getJSONObject("user");val id=u.getString("id");val p=rows(api("/rest/v1/profiles?select=role,name,phone&id=eq."+id,t)).firstOrNull();if(p?.optString("role")!=role)throw Exception("This account is not authorized for this app");if(account!=id){basket.clear();basket.addAll(runCatching{rows(prefs.getString("cart_"+id,"[]").orEmpty())}.getOrDefault(emptyList()))};account=id;email=u.optString("email");name=p?.optString("name").orEmpty();phone=p?.optString("phone").orEmpty();refreshSecret=auth.getString("refresh_token");prefs.edit().putString("session",seal(refreshSecret)).apply();token=t;password=""}
 LaunchedEffect(Unit){val saved=prefs.getString("session",null);if(saved!=null){busy=true;try{adopt(JSONObject(api("/auth/v1/token?grant_type=refresh_token",body=JSONObject().put("refresh_token",unseal(saved)))));refresh()}catch(e:Exception){error="Session restore failed. Please sign in or retry.";token=""}finally{busy=false}}}
 LaunchedEffect(token){if(token.isNotEmpty()){delay(45*60*1000L);if(refreshSecret.isNotEmpty())try{adopt(JSONObject(api("/auth/v1/token?grant_type=refresh_token",body=JSONObject().put("refresh_token",refreshSecret))))}catch(e:Exception){error="Session expired. Sign in again.";token=""}}}
 LaunchedEffect(account){if(account.isNotEmpty())snapshotFlow{basket.toList()}.collect{items->prefs.edit().putString("cart_"+account,JSONArray(items).toString()).apply()}}
 suspend fun selectLocation(l:Location){location=null;val allowed=api("/rest/v1/rpc/in_delivery_area",token,JSONObject().put("lat",l.latitude).put("lng",l.longitude));if(allowed.trim()!="true"){location=null;throw Exception("Delivery unavailable at this location")};val a=withContext(Dispatchers.IO){runCatching{Geocoder(context).getFromLocation(l.latitude,l.longitude,1)?.firstOrNull()}.getOrNull()};location=l;if(a!=null){address=a.getAddressLine(0).orEmpty();pin=a.postalCode.orEmpty()}}
 suspend fun detect(){selectLocation(locate(context))}
 val permission=rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()){grants->if(grants[Manifest.permission.ACCESS_FINE_LOCATION]==true)work{detect()}else error="Precise location permission is required"}
 LaunchedEffect(tab,token){if(role=="customer"&&tab=="Orders"&&token.isNotEmpty()){while(true){delay(15000);if(!busy)runCatching{refresh()}}}}
 LaunchedEffect(address,pin){if(role=="customer")prefs.edit().putString("address",address).putString("pin",pin).apply()}
 val notifyPermission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){granted->if(!granted)error="Notifications disabled"}
 LaunchedEffect(account){if(account.isNotEmpty()){savedAddresses=runCatching{rows(prefs.getString("addresses_"+account,"[]").orEmpty())}.getOrDefault(emptyList())}}
 LaunchedEffect(token){if(role=="customer"&&token.isNotEmpty()){if(android.os.Build.VERSION.SDK_INT>=33&&context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)notifyPermission.launch(Manifest.permission.POST_NOTIFICATIONS);while(true){val authToken=token;FirebaseMessaging.getInstance().token.addOnSuccessListener{value->if(token==authToken)scope.launch{runCatching{api("/rest/v1/rpc/register_push_token",authToken,JSONObject().put("p_token",value));pushToken=value}}};delay(60000)}}}
 LaunchedEffect(tracking,token){riderPosition=null;val id=tracking;if(id!=null&&token.isNotEmpty())while(true){riderPosition=runCatching{rows(api("/rest/v1/rpc/track_my_rider",token,JSONObject().put("p_id",id))).firstOrNull()}.getOrNull();delay(15000)}}
 if(tracking!=null)AlertDialog(onDismissRequest={tracking=null},confirmButton={TextButton(onClick={tracking=null}){Text("Close")}},title={Text("Live rider location")},text={val pos=riderPosition;if(pos==null)Text("Waiting for current rider GPS…")else NativeMap(pos.getDouble("lat"),pos.getDouble("lng"))})
 Scaffold(bottomBar={if(role=="customer"&&token.isNotEmpty())NavigationBar{listOf("Shops","Cart","Orders","Profile").forEachIndexed{i,t->NavigationBarItem(selected=tab==t,onClick={if(!busy){tab=t;category="All";query="";if(t=="Products")shopId="";work{refresh()}}},icon={Text(listOf("⌂","▣","☷","●")[i])},label={Text(if(t=="Shops")"Explore" else t)})}}},topBar={if(role!="customer"||token.isEmpty())TopAppBar(title={Text(when(role){"admin"->"BwrCart Admin";"rider"->"BwrCart Partner";else->"BwrCart"})},actions={if(token.isNotEmpty())TextButton(onClick={work{if(pushToken.isNotEmpty())api("/rest/v1/rpc/unregister_push_token",token,JSONObject().put("p_token",pushToken));if(role=="customer")FirebaseMessaging.getInstance().deleteToken();pushToken="";prefs.edit().remove("session").apply();account="";refreshSecret="";token="";password="";data=emptyList();basket.clear()}}){Text("Sign out")}})}){pad->
 val screenAlpha=remember{Animatable(1f)}
 LaunchedEffect(tab){screenAlpha.snapTo(.65f);screenAlpha.animateTo(1f,tween(220))}
 Column(Modifier.graphicsLayer{alpha=screenAlpha.value;translationX=(1f-screenAlpha.value)*32f}.padding(pad).padding(horizontal=14.dp,vertical=6.dp).fillMaxSize().then(if(token.isEmpty())Modifier.verticalScroll(rememberScrollState()) else Modifier),verticalArrangement=Arrangement.spacedBy(6.dp)){
 if(token.isEmpty()){
 Image(painterResource(R.drawable.logo),contentDescription="BwrCart logo",modifier=Modifier.size(104.dp).align(Alignment.CenterHorizontally))
 Text(if(signup)"Create your account" else "Welcome to BwrCart",style=MaterialTheme.typography.headlineMedium)
 if(signup){OutlinedTextField(name,{name=it},label={Text("Full name")},singleLine=true,modifier=Modifier.fillMaxWidth());OutlinedTextField(phone,{phone=it},label={Text("Mobile number")},singleLine=true,modifier=Modifier.fillMaxWidth(),keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Phone))}
 OutlinedTextField(email,{email=it},label={Text("Email")},singleLine=true,modifier=Modifier.fillMaxWidth(),keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Email))
 OutlinedTextField(password,{password=it},label={Text("Password")},singleLine=true,visualTransformation=PasswordVisualTransformation(),modifier=Modifier.fillMaxWidth())
 if(signup)Button(enabled=!busy,onClick={work{
 if(name.isBlank()||!phone.matches(Regex("[0-9]{10}"))||!android.util.Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches()||password.length<6)throw Exception("Enter your name, valid email and at least 6 password characters")
 api("/auth/v1/signup",body=JSONObject().put("email",email.trim()).put("password",password).put("data",JSONObject().put("name",name.trim()).put("customer_name",name.trim()).put("phone",phone).put("customer_phone",phone)))
 signup=false;password="";notice="Account registration submitted. Sign in, or check your email if confirmation is required."
 }},modifier=Modifier.fillMaxWidth()){Text("Create account")}
 else Button(enabled=!busy,onClick={work{val auth=JSONObject(api("/auth/v1/token?grant_type=password",body=JSONObject().put("email",email.trim()).put("password",password)));adopt(auth);refresh()}},modifier=Modifier.fillMaxWidth()){Text("Sign in")}
 if(role=="customer")TextButton(enabled=!busy,onClick={signup=!signup;error="";notice=""},modifier=Modifier.fillMaxWidth()){Text(if(signup)"Already have an account? Sign in" else "New to BwrCart? Create account")}
 if(!signup)TextButton(enabled=!busy,onClick={work{if(!android.util.Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches())throw Exception("Enter a valid email first");api("/auth/v1/recover",body=JSONObject().put("email",email.trim()));notice="If registered, a reset email will be sent."}}){Text("Forgot password?")}
 if(notice.isNotEmpty())Text(notice)
 }else{
 AnimatedVisibility(confirmed.isNotEmpty(),enter=fadeIn()+scaleIn(),exit=fadeOut()){Surface(color=Color(0xFFE5F6EB),shape=RoundedCornerShape(16.dp)){Row(Modifier.fillMaxWidth().padding(16.dp),verticalAlignment=Alignment.CenterVertically){Text("✓",fontSize=32.sp,color=Color(0xFF16834B));Text(confirmed,Modifier.weight(1f).padding(8.dp),color=Color(0xFF16834B));TextButton(onClick={confirmed=""}){Text("Close")}}}}
 if(role=="customer"&&tab=="Shops"){Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Column(Modifier.weight(1f)){Text("Delivering to",fontSize=11.sp,color=Color.Gray);Text("Barua Sagar, Jhansi",fontSize=20.sp,fontWeight=FontWeight.Bold)};TextButton(onClick={tab="Profile"}){Text("Account")}}}else Text(if(role=="customer")tab else "Barua Sagar • Jhansi",style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold)
 val tabs=if(role=="customer")listOf("Shops","Products")else if(role=="admin")listOf("Orders","Shops","Products","Riders")else listOf("Orders","Earnings")
 if(role!="customer"||tab in listOf("Shops","Products"))Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly){tabs.forEach{t->TextButton(onClick={if(!busy){tab=t;work{refresh()}}}){Text(t,color=if(tab==t)MaterialTheme.colorScheme.primary else Color.Gray)}}}
 if(tab=="Profile"){
 Text("Your account",style=MaterialTheme.typography.headlineMedium)
 Text(email)
 OutlinedTextField(name,{name=it},label={Text("Name")},modifier=Modifier.fillMaxWidth())
 OutlinedTextField(phone,{phone=it},label={Text("Mobile")},modifier=Modifier.fillMaxWidth())
 OutlinedTextField(address,{address=it},label={Text("Saved address")},modifier=Modifier.fillMaxWidth())
 OutlinedTextField(pin,{pin=it},label={Text("PIN code")},modifier=Modifier.fillMaxWidth())
 Text("Customer care: 9118572113")
 TextButton(onClick={context.startActivity(android.content.Intent(android.content.Intent.ACTION_DIAL,android.net.Uri.parse("tel:9118572113")))}){Text("Call support")}
 }else if(tab=="Cart"||tab=="Checkout"){
 Text(if(tab=="Cart")"Your basket" else "Checkout",style=MaterialTheme.typography.headlineSmall)
 LazyColumn(Modifier.weight(1f)){items(basket.toList()){item->Card(Modifier.fillMaxWidth().padding(vertical=4.dp)){Row(Modifier.padding(12.dp),verticalAlignment=Alignment.CenterVertically){Text(item.optString("name"),Modifier.weight(1f));Text("₹"+item.optString("price"));TextButton(onClick={basket.remove(item)}){Text("Remove")}}}}}
 Text("Subtotal ₹"+basket.sumOf{it.optDouble("price",0.0)})
 Text("Delivery ₹"+fee+" • Total ₹"+(fee+basket.sumOf{it.optDouble("price",0.0)}))
 if(tab=="Cart"){Button(onClick={tab="Checkout"},enabled=basket.isNotEmpty(),modifier=Modifier.fillMaxWidth()){Text("Continue to checkout")}}else{
 OutlinedTextField(name,{name=it},label={Text("Customer name")},modifier=Modifier.fillMaxWidth())
 OutlinedTextField(phone,{phone=it},label={Text("Phone")},modifier=Modifier.fillMaxWidth())
 OutlinedTextField(address,{address=it},label={Text("Delivery address")},modifier=Modifier.fillMaxWidth())
 OutlinedTextField(pin,{pin=it},label={Text("PIN code")},modifier=Modifier.fillMaxWidth())
 TextButton(onClick={if(context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED)work{detect()}else permission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION))}){Text(if(location==null)"Detect delivery location" else "Location verified • Change")}
 if(location!=null){val l=location!!;NativeMap(l.latitude,l.longitude){lat,lng->work{selectLocation(Location("map").apply{latitude=lat;longitude=lng})}}}
 if(savedAddresses.isNotEmpty())Row(Modifier.horizontalScroll(rememberScrollState())){savedAddresses.forEachIndexed{i,a->TextButton(onClick={work{selectLocation(Location("saved").apply{latitude=a.getDouble("lat");longitude=a.getDouble("lng")});address=a.optString("address");pin=a.optString("pin")}}){Text("Address "+(i+1))}}}
 TextButton(enabled=location!=null&&address.isNotBlank(),onClick={val l=location!!;savedAddresses=(savedAddresses+JSONObject().put("address",address).put("pin",pin).put("lat",l.latitude).put("lng",l.longitude)).takeLast(10);prefs.edit().putString("addresses_"+account,JSONArray(savedAddresses).toString()).apply()}){Text("Save this address")}
 Text("Cash on delivery")
 Button(onClick={work{val l=location?:throw Exception("Verify delivery location first");if(name.isBlank()||!phone.matches(Regex("[0-9]{10}"))||!pin.matches(Regex("[0-9]{6}"))||address.length<5)throw Exception("Complete delivery details");val items=JSONArray();basket.groupBy{it.getLong("id")}.forEach{(id,products)->items.put(JSONObject().put("id",id).put("qty",products.size))};val id=api("/rest/v1/rpc/place_local_order",token,JSONObject().put("p_items",items).put("p_name",name).put("p_phone",phone).put("p_address",address+" - "+pin).put("p_lat",l.latitude).put("p_lng",l.longitude));basket.clear();confirmed="Order #"+id+" placed successfully";tab="Orders";refresh()}},enabled=basket.isNotEmpty()&&!busy,modifier=Modifier.fillMaxWidth()){Text("Place COD order")}
 }

 }else{
 OutlinedTextField(query,{query=it},label={Text("Search "+tab.lowercase())},modifier=Modifier.fillMaxWidth(),singleLine=true)
 if(role=="customer"&&tab in listOf("Shops","Products")){Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)){listOf("All","Food","Grocery","Sweets").forEach{cat->FilterChip(selected=category==cat,onClick={category=cat},label={Text(cat)})}};Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)){(if(tab=="Products")listOf("Recommended","Price low","Price high","Name")else listOf("Recommended","Name")).forEach{s->FilterChip(selected=sort==s,onClick={sort=s},label={Text(s)})}}}
 if(role!="customer")TextButton(onClick={work{refresh()}}){Text("Refresh")}
 if(data.isEmpty()&&!busy)Text("No records available")
 LazyColumn(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(12.dp)){items(data.filter{row->row.toString().contains(query,true)&&(role!="customer"||tab !in listOf("Shops","Products")||category=="All"||row.optString("category").let{v->v.contains(category,true)||(category=="Grocery"&&v.contains("station",true))||(category=="Food"&&v.contains("restaurant",true))})}.let{list->when(sort){"Price low"->list.sortedBy{it.optDouble("price",0.0)};"Price high"->list.sortedByDescending{it.optDouble("price",0.0)};"Name"->list.sortedBy{it.optString("name")};else->list}}){row->
 ElevatedCard(Modifier.fillMaxWidth().animateItem()){Column(Modifier.padding(10.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
 if(role=="customer"&&tab in listOf("Shops","Products"))CatalogPhoto(row.optString("image_url"),row.optString("category"))
 Text(row.optString("name","Order #"+row.optString("id")),style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold)
 Text(row.optString("category",row.optString("status")),color=MaterialTheme.colorScheme.primary)
 if(row.has("price"))Text("₹"+row.optString("price"),style=MaterialTheme.typography.titleMedium)
 if(row.has("total"))Text("₹"+row.optString("total"),style=MaterialTheme.typography.titleMedium)
 Text(row.optString("address",row.optString("description")))
 if(role=="customer"&&tab=="Products"){val qty=basket.count{it.optString("id")==row.optString("id")};Row(verticalAlignment=Alignment.CenterVertically){if(qty>0){OutlinedButton(onClick={basket.firstOrNull{it.optString("id")==row.optString("id")}?.let{basket.remove(it)}}){Text("−")};Text(qty.toString(),Modifier.padding(12.dp))};Button(enabled=qty<20,onClick={basket.add(row)}){Text(if(qty==0)"ADD +" else "+")}}}
 if(role=="customer"&&tab=="Shops")TextButton(onClick={shopId=row.optString("id");tab="Products";work{refresh()}}){Text("View menu")}
 if(role=="customer"&&tab=="Orders"&&row.optString("status")=="delivered"){var rating by remember(row.optString("id")){mutableStateOf(5)};var review by remember(row.optString("id")){mutableStateOf("")};Row{(1..5).forEach{n->TextButton(onClick={rating=n}){Text(if(n<=rating)"★" else "☆")}}};OutlinedTextField(review,{review=it},label={Text("Review")});TextButton(onClick={work{api("/rest/v1/rpc/review_order",token,JSONObject().put("p_id",row.getLong("id")).put("p_rating",rating).put("p_review",review));confirmed="Review saved"}}){Text("Submit review")}}
 if(role=="customer"&&tab=="Orders"&&row.optString("status")=="picked_up")TextButton(onClick={tracking=row.getLong("id")}){Text("Track rider live")}
 if(role=="customer"&&tab=="Orders"&&row.optString("status") in listOf("pending","accepted","preparing","ready","assigned"))TextButton(enabled=!busy,onClick={work{api("/rest/v1/rpc/cancel_customer_order",token,JSONObject().put("p_id",row.getLong("id")));refresh()}}){Text("Cancel order (within 60 seconds)")}
 if(role=="rider"&&tab=="Orders"){
 val status=row.optString("status")
 if(status=="assigned")Button(enabled=!busy,onClick={work{api("/rest/v1/rpc/respond_delivery",token,JSONObject().put("p_id",row.getLong("id")).put("p_accept",true));refresh()}}){Text("Accept delivery")}
 if(status=="assigned"||status=="picked_up")Button(enabled=!busy,onClick={work{api("/rest/v1/rpc/advance_order",token,JSONObject().put("p_id",row.getLong("id")).put("p_status",if(status=="assigned")"picked_up" else "delivered"));refresh()}}){Text(if(status=="assigned")"Confirm pickup" else "Complete delivery")}
 }
 if(role=="admin"&&tab=="Orders"){
 val next=when(row.optString("status")){"pending"->"accepted";"accepted"->"preparing";"preparing"->"ready";else->""}
 if(next.isNotEmpty())Button(enabled=!busy,onClick={work{api("/rest/v1/rpc/advance_order",token,JSONObject().put("p_id",row.getLong("id")).put("p_status",next));refresh()}}){Text(next.replaceFirstChar{it.uppercase()})}
 }
 }} }}
 }
 }
 if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
 if(error.isNotEmpty())Text(error,color=MaterialTheme.colorScheme.error)
 }
 }
}
