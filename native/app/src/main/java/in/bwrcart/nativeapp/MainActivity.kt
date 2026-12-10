package `in`.bwrcart.nativeapp
import android.os.Bundle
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
private fun rows(s:String):List<JSONObject>{val a=JSONArray(s);return (0 until a.length()).map{a.getJSONObject(it)}}
class MainActivity:ComponentActivity(){
 override fun onCreate(savedInstanceState:Bundle?){super.onCreate(savedInstanceState);setContent{MaterialTheme(colorScheme=lightColorScheme(primary=Color(0xFFD52D46))){Screen()}}}
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun Screen(){
 val role=BuildConfig.ROLE
 var signup by remember{mutableStateOf(false)};var name by remember{mutableStateOf("")};var phone by remember{mutableStateOf("")};var notice by remember{mutableStateOf("")}
 var token by remember{mutableStateOf("")};var email by remember{mutableStateOf("")};var password by remember{mutableStateOf("")};var error by remember{mutableStateOf("")};var busy by remember{mutableStateOf(false)};var data by remember{mutableStateOf(emptyList<JSONObject>())};var tab by remember{mutableStateOf(if(role=="customer")"Shops" else "Orders")};var query by remember{mutableStateOf("")};val scope=rememberCoroutineScope()
 val basket=remember{mutableStateListOf<JSONObject>()};var address by remember{mutableStateOf("")};var shopId by remember{mutableStateOf("")}
 suspend fun refresh(){if(tab=="Cart")return;val path=when(tab){"Shops"->"/rest/v1/shops?select=id,name,category,address&active=eq.true";"Products"->"/rest/v1/products?select=id,name,price,description&available=eq.true"+(if(shopId.isNotEmpty())"&shop_id=eq."+shopId else "");"Riders"->"/rest/v1/profiles?select=id,name,phone&role=eq.rider";"Earnings"->"/rest/v1/orders?select=id,status,total,rider_fee&status=eq.delivered";else->"/rest/v1/orders?select=id,status,total,customer_name,address&order=id.desc"};data=rows(api(path,token))}
 fun work(block:suspend ()->Unit){if(busy)return;busy=true;error="";scope.launch{try{block()}catch(e:Exception){error=e.message?:"Request failed"}finally{busy=false}}}
 Scaffold(topBar={TopAppBar(title={Text(when(role){"admin"->"BwrCart Admin";"rider"->"BwrCart Partner";else->"BwrCart"})},actions={if(token.isNotEmpty())TextButton(onClick={token="";password="";data=emptyList()}){Text("Sign out")}})}){pad->
 Column(Modifier.padding(pad).padding(16.dp).fillMaxSize().then(if(token.isEmpty())Modifier.verticalScroll(rememberScrollState()) else Modifier),verticalArrangement=Arrangement.spacedBy(12.dp)){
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
 else Button(enabled=!busy,onClick={work{val auth=JSONObject(api("/auth/v1/token?grant_type=password",body=JSONObject().put("email",email.trim()).put("password",password)));val t=auth.getString("access_token");val id=auth.getJSONObject("user").getString("id");val p=rows(api("/rest/v1/profiles?select=role&id=eq."+id,t));if(p.firstOrNull()?.optString("role")!=role)throw Exception("This account is not authorized for this app");token=t;password="";refresh()}},modifier=Modifier.fillMaxWidth()){Text("Sign in")}
 if(role=="customer")TextButton(enabled=!busy,onClick={signup=!signup;error="";notice=""},modifier=Modifier.fillMaxWidth()){Text(if(signup)"Already have an account? Sign in" else "New to BwrCart? Create account")}
 if(!signup)TextButton(enabled=!busy,onClick={work{if(!android.util.Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches())throw Exception("Enter a valid email first");api("/auth/v1/recover",body=JSONObject().put("email",email.trim()));notice="If registered, a reset email will be sent."}}){Text("Forgot password?")}
 if(notice.isNotEmpty())Text(notice)
 }else{
 Text("Barua Sagar • Jhansi",style=MaterialTheme.typography.titleMedium)
 val tabs=if(role=="customer")listOf("Shops","Products","Cart","Orders")else if(role=="admin")listOf("Orders","Shops","Products","Riders")else listOf("Orders","Earnings")
 Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly){tabs.forEach{t->TextButton(onClick={if(!busy){tab=t;work{refresh()}}}){Text(t,color=if(tab==t)MaterialTheme.colorScheme.primary else Color.Gray)}}}
 if(tab=="Cart"){
 Text("Your basket",style=MaterialTheme.typography.headlineSmall)
 LazyColumn(Modifier.weight(1f)){items(basket.toList()){item->Card(Modifier.fillMaxWidth().padding(vertical=4.dp)){Row(Modifier.padding(12.dp),verticalAlignment=Alignment.CenterVertically){Text(item.optString("name"),Modifier.weight(1f));Text("₹"+item.optString("price"));TextButton(onClick={basket.remove(item)}){Text("Remove")}}}}}
 Text("Subtotal ₹"+basket.sumOf{it.optDouble("price",0.0)})
 OutlinedTextField(name,{name=it},label={Text("Customer name")},modifier=Modifier.fillMaxWidth())
 OutlinedTextField(phone,{phone=it},label={Text("Phone")},modifier=Modifier.fillMaxWidth())
 OutlinedTextField(address,{address=it},label={Text("Delivery address")},modifier=Modifier.fillMaxWidth())
 Text("Cash on delivery • Location verification required")
 Button(onClick={error="Delivery GPS verification is not integrated in this build."},enabled=basket.isNotEmpty(),modifier=Modifier.fillMaxWidth()){Text("Continue to checkout")}
 }else{
 OutlinedTextField(query,{query=it},label={Text("Search "+tab.lowercase())},modifier=Modifier.fillMaxWidth(),singleLine=true)
 TextButton(onClick={work{refresh()}}){Text("Refresh")}
 if(data.isEmpty()&&!busy)Text("No records available")
 LazyColumn(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(12.dp)){items(data.filter{it.toString().contains(query,true)}){row->
 ElevatedCard(Modifier.fillMaxWidth()){Column(Modifier.padding(18.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
 Text(row.optString("name","Order #"+row.optString("id")),style=MaterialTheme.typography.titleLarge)
 Text(row.optString("category",row.optString("status")),color=MaterialTheme.colorScheme.primary)
 if(row.has("price"))Text("₹"+row.optString("price"),style=MaterialTheme.typography.titleMedium)
 if(row.has("total"))Text("₹"+row.optString("total"),style=MaterialTheme.typography.titleMedium)
 Text(row.optString("address",row.optString("description")))
 if(role=="customer"&&tab=="Products")Button(onClick={basket.add(row)}){Text("ADD +")}
 if(role=="customer"&&tab=="Shops")Button(onClick={shopId=row.optString("id");tab="Products";work{refresh()}}){Text("View menu")}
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
