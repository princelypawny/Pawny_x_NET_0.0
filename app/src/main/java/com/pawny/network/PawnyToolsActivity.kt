package com.pawny.network

import android.app.Activity
import android.app.AlertDialog
import android.content.ContentValues
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.provider.DocumentsContract
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.documentfile.provider.DocumentFile
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.MultiFormatWriter
import com.google.zxing.integration.android.IntentIntegrator
import java.io.FileInputStream
import java.util.Locale

/** Native Tools hub: QR create/read, image compression, and SAF-based file operations. */
class PawnyToolsActivity : Activity() {
    private val light get() = when (getSharedPreferences("pawny_appearance", MODE_PRIVATE).getString("theme", "dark")) {
        "light" -> true
        "system" -> (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) != android.content.res.Configuration.UI_MODE_NIGHT_YES
        else -> false
    }
    private val bg get() = if (light) Color.rgb(244,241,250) else Color.rgb(9,6,16)
    private val ink get() = if (light) Color.rgb(33,26,47) else Color.rgb(248,244,255)
    private val muted get() = if (light) Color.rgb(103,91,125) else Color.rgb(185,171,207)
    private val accent get() = if (light) Color.rgb(105,64,190) else Color.rgb(166,116,255)
    private lateinit var root: LinearLayout
    private var qrBitmap: Bitmap? = null
    private var folder: DocumentFile? = null
    private val openImage = 7301
    private val compressImage = 7302
    private val openFolder = 7303
    private val moveFolder = 7304
    private var pendingMove: DocumentFile? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = bg
        window.navigationBarColor = bg
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18),dp(16),dp(18),dp(22))
            setBackgroundColor(bg)
        }
        root.addView(text("PAWNY  /  TOOLS",22f,ink,true))
        root.addView(text("DEVICE UTILITIES • FILES • QR • MEDIA",10f,muted,true).apply { setPadding(0,dp(4),0,dp(14)) })
        root.addView(button("OPEN MEDIA HUB • MUSIC & VIDEO",panelColor()) {
            startActivity(Intent(this, PawnyMediaHubActivity::class.java))
        }.apply { textSize = 12f }, LinearLayout.LayoutParams(-1,dp(46)).apply { bottomMargin=dp(8) })
        root.addView(button("OPEN LINK / MEDIA DOWNLOADER",accent) {
            startActivity(Intent(this, UniversalMediaDownloaderActivity::class.java))
        }.apply { textSize = 12f }, LinearLayout.LayoutParams(-1,dp(48)).apply { bottomMargin=dp(8) })
        root.addView(text("Paste a public media URL, inspect available formats, choose quality and follow the persistent download queue.",10f,muted,false).apply { setPadding(dp(3),0,dp(3),dp(10)) })
        section("QR & BARCODE")
        val qrInput = EditText(this).apply {
            hint = "Paste a link or enter text"
            setTextColor(ink); setHintTextColor(muted); textSize=14f
            setPadding(dp(12),dp(10),dp(12),dp(10)); background=surface()
        }
        root.addView(qrInput,LinearLayout.LayoutParams(-1,dp(52)))
        val qrPreview = ImageView(this).apply {
            visibility = android.view.View.GONE
            scaleType = ImageView.ScaleType.FIT_CENTER
            setBackgroundColor(Color.WHITE)
            setPadding(dp(8),dp(8),dp(8),dp(8))
        }
        root.addView(qrPreview,LinearLayout.LayoutParams(-1,dp(220)).apply { topMargin=dp(10) })
        root.addView(button("GENERATE QR CODE",accent) {
            val value=qrInput.text.toString().trim()
            if(value.isBlank()){message("Enter a URL or text first.");return@button}
            runCatching {
                val matrix=MultiFormatWriter().encode(value,BarcodeFormat.QR_CODE,640,640)
                val pixels=IntArray(640*640)
                for(y in 0 until 640)for(x in 0 until 640)pixels[y*640+x]=if(matrix[x,y])Color.BLACK else Color.WHITE
                Bitmap.createBitmap(pixels,640,640,Bitmap.Config.ARGB_8888)
            }.onSuccess { qrBitmap=it;qrPreview.setImageBitmap(it);qrPreview.visibility=android.view.View.VISIBLE }
                .onFailure { message("QR generation failed: ${it.message}") }
        })
        root.addView(button("SAVE QR TO DOWNLOADS",panelColor()) {
            val bmp=qrBitmap
            if(bmp==null){message("Generate a QR code first.");return@button}
            runCatching { saveBitmap(bmp,"PAWNY_QR_${System.currentTimeMillis()}.png",Bitmap.CompressFormat.PNG,100) }
                .onSuccess { message("QR saved to Downloads/PAWNY X NETWORK.") }
                .onFailure { message("Could not save QR: ${it.message}") }
        })
        root.addView(button("SCAN QR / BARCODE WITH CAMERA",accent) {
            runCatching { IntentIntegrator(this).setDesiredBarcodeFormats(IntentIntegrator.ALL_CODE_TYPES).setPrompt("Scan a QR code or barcode").setBeepEnabled(false).setOrientationLocked(false).initiateScan() }
                .onFailure { message("Camera scanner unavailable: ${it.message}") }
        })
        root.addView(button("SCAN QR / BARCODE FROM IMAGE",panelColor()) {
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE),openImage)
        })
        section("IMAGE UTILITIES")
        root.addView(button("COMPRESS AN IMAGE",accent) {
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE),compressImage)
        })
        root.addView(text("Image compression creates a separate JPEG copy in Downloads and leaves the original untouched. Video compression is not included in this native tools pass.",10f,muted,false).apply { setPadding(dp(3),dp(7),dp(3),dp(10)) })
        section("FILE MANAGER")
        root.addView(button("OPEN DOWNLOADS / FOLDER",accent) {
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT_TREE),openFolder)
        })
        root.addView(button("REFRESH SELECTED FOLDER",panelColor()) { showFolderContents() })
        root.addView(text("The file manager uses Android's Storage Access Framework. You choose the folder; PAWNY does not request broad storage access.",10f,muted,false).apply { setPadding(dp(3),dp(7),dp(3),dp(10)) })
        setContentView(ScrollView(this).apply { addView(root) })
    }

    private fun section(title:String){root.addView(text(title,12f,accent,true).apply{setPadding(dp(2),dp(17),dp(2),dp(7))})}
    private fun showFolderContents(){
        val dir=folder
        if(dir==null){message("Choose a folder first.");return}
        val entries=runCatching{dir.listFiles().sortedBy{it.name?.lowercase(Locale.US)}}.getOrElse{message("Unable to read folder: ${it.message}");return}
        if(entries.isEmpty()){message("This folder is empty.");return}
        AlertDialog.Builder(this).setTitle("FILES • ${dir.name ?: "Selected folder"}")
            .setItems(entries.map{(if(it.isDirectory)"▣  " else "▤  ")+(it.name ?: "Unnamed")}.toTypedArray()){_,index->fileActions(entries[index])}
            .setPositiveButton("Close",null).show()
    }

    private fun fileActions(file:DocumentFile){
        val actions=arrayOf("Open / preview","Share","Rename","Delete","Move to another folder")
        AlertDialog.Builder(this).setTitle(file.name ?: "File").setItems(actions){_,which->when(which){
            0->openDocument(file)
            1->shareDocument(file)
            2->renameDocument(file)
            3->AlertDialog.Builder(this).setTitle("Delete file?").setMessage(file.name ?: "This item")
                .setPositiveButton("Delete"){_,_->if(file.delete())message("Deleted.")else message("Android could not delete this item.")}.setNegativeButton("Cancel",null).show()
            4->{ pendingMove=file; startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT_TREE),moveFolder) }
        }}.show()
    }
    private fun openDocument(file:DocumentFile){
        if(file.isDirectory){folder=file;showFolderContents();return}
        val mime=contentResolver.getType(file.uri) ?: "*/*"
        runCatching{startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(file.uri,mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))}
            .onFailure{message("No installed app can open this file.")}
    }
    private fun shareDocument(file:DocumentFile){
        runCatching{startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType(contentResolver.getType(file.uri) ?: "*/*")
            .putExtra(Intent.EXTRA_STREAM,file.uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),"Share with"))}
            .onFailure{message("Unable to share this file.")}
    }
    private fun renameDocument(file:DocumentFile){
        val input=EditText(this).apply{setText(file.name ?: "");setSingleLine(true)}
        AlertDialog.Builder(this).setTitle("RENAME FILE").setView(input)
            .setPositiveButton("Rename"){_,_->val name=input.text.toString().trim()
                if(name.isBlank())message("File name cannot be empty.")
                else if(file.renameTo(name))message("Renamed to $name")else message("Android could not rename this item.")}.setNegativeButton("Cancel",null).show()
    }

    private fun scanImage(uri:Uri){
        Thread{
            val result=runCatching{
                val bitmap=contentResolver.openInputStream(uri).use{BitmapFactory.decodeStream(it)} ?: error("Image could not be decoded")
                val scale=minOf(1f,1800f/maxOf(bitmap.width,bitmap.height))
                val scaled=if(scale<1f)Bitmap.createScaledBitmap(bitmap,(bitmap.width*scale).toInt().coerceAtLeast(1),(bitmap.height*scale).toInt().coerceAtLeast(1),true)else bitmap
                val pixels=IntArray(scaled.width*scaled.height);scaled.getPixels(pixels,0,scaled.width,0,0,scaled.width,scaled.height)
                val source=RGBLuminanceSource(scaled.width,scaled.height,pixels)
                MultiFormatReader().decode(BinaryBitmap(HybridBinarizer(source))).text
            }
            runOnUiThread{message(result.fold({"SCANNED CONTENT\n\n$it"},{"No readable QR/barcode found: ${it.message}"}))}
        }.start()
    }

    private fun compressImage(uri:Uri){
        Thread{
            val result=runCatching{
                val options=BitmapFactory.Options().apply{inJustDecodeBounds=true}
                contentResolver.openInputStream(uri).use{BitmapFactory.decodeStream(it,null,options)}
                options.inSampleSize=1
                while(options.outWidth/options.inSampleSize>1920 || options.outHeight/options.inSampleSize>1920)options.inSampleSize*=2
                options.inJustDecodeBounds=false
                val bitmap=contentResolver.openInputStream(uri).use{BitmapFactory.decodeStream(it,null,options)} ?: error("Image decode failed")
                saveBitmap(bitmap,"PAWNY_COMPRESSED_${System.currentTimeMillis()}.jpg",Bitmap.CompressFormat.JPEG,78)
            }
            runOnUiThread{message(result.fold({"Compressed copy saved to Downloads/PAWNY X NETWORK."},{"Compression failed: ${it.message}"}))}
        }.start()
    }

    private fun saveBitmap(bitmap:Bitmap,name:String,format:Bitmap.CompressFormat,quality:Int){
        val values=ContentValues().apply{
            put(MediaStore.MediaColumns.DISPLAY_NAME,name)
            put(MediaStore.MediaColumns.MIME_TYPE,if(format==Bitmap.CompressFormat.PNG)"image/png" else "image/jpeg")
            if(android.os.Build.VERSION.SDK_INT>=29)put(MediaStore.MediaColumns.RELATIVE_PATH,Environment.DIRECTORY_DOWNLOADS+"/PAWNY X NETWORK")
        }
        val uri=(if(android.os.Build.VERSION.SDK_INT>=29)contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,values)
            else contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,values)) ?: error("Unable to create output file")
        try {
            contentResolver.openOutputStream(uri)?.use{out->if(!bitmap.compress(format,quality,out))error("Image encoder failed")}
                ?:error("Unable to open output file")
        }catch(e:Exception){contentResolver.delete(uri,null,null);throw e}
    }

    private fun message(value:String){AlertDialog.Builder(this).setTitle("PAWNY TOOLS").setMessage(value).setPositiveButton("OK",null).show()}
    private fun surface()=android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
        if(light)intArrayOf(0xE8FFFFFF.toInt(),0xD9F7F3FF.toInt())else intArrayOf(0xD43F2B5D.toInt(),0xC51B1230.toInt()))
        .apply{cornerRadius=dp(18).toFloat();setStroke(dp(1),0x557E5BB5)}
    private fun panelColor()=if(light)Color.WHITE else Color.rgb(53,39,73)
    private fun text(value:String,size:Float,color:Int,bold:Boolean)=TextView(this).apply{text=value;textSize=size;setTextColor(color);if(bold)typeface=android.graphics.Typeface.DEFAULT_BOLD}
    private fun button(label:String,color:Int,click:()->Unit)=android.widget.Button(this).apply{
        text=label;textSize=11f;isAllCaps=false;setTextColor(ink)
        background=android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
            if(light)intArrayOf(0xBFFFFFFF.toInt(),0x88E8EDF5.toInt())else intArrayOf(0x66FFFFFF,0x331D2433))
            .apply{cornerRadius=dp(13).toFloat();setStroke(dp(1),if(light)0x88747B8A.toInt()else 0x66FFFFFF)}
        stateListAnimator=null;elevation=dp(2).toFloat()
        setOnTouchListener{view,event->when(event.actionMasked){
            android.view.MotionEvent.ACTION_DOWN->view.alpha=0.72f
            android.view.MotionEvent.ACTION_UP,android.view.MotionEvent.ACTION_CANCEL->view.alpha=1f
        };false}
        setOnClickListener{click()}
    }
    private fun dp(value:Int)=(value*resources.displayMetrics.density).toInt()

    @Deprecated("Deprecated in Android 11; kept for Android 11 compatibility")
    override fun onActivityResult(requestCode:Int,resultCode:Int,data:Intent?){
        super.onActivityResult(requestCode,resultCode,data)
        val scan = IntentIntegrator.parseActivityResult(requestCode,resultCode,data)
        if(scan != null){ if(scan.contents != null) message("SCANNED CONTENT\\n\\n" + scan.contents) else message("Scan cancelled."); return }
        if(resultCode!=RESULT_OK)return
        val uri=data?.data ?: return
        when(requestCode){
            openImage->scanImage(uri)
            compressImage->compressImage(uri)
            openFolder->{
                contentResolver.takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                folder=DocumentFile.fromTreeUri(this,uri)
                showFolderContents()
            }
            moveFolder->{
                contentResolver.takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                val source=pendingMove; pendingMove=null
                val destination=DocumentFile.fromTreeUri(this,uri)
                val result=runCatching {
                    val sourceFile=source ?: error("The source file is unavailable.")
                    val sourceParent=sourceFile.parentFile ?: error("The source folder is unavailable.")
                    val destinationUri=DocumentsContract.buildDocumentUriUsingTree(uri,DocumentsContract.getTreeDocumentId(uri))
                    DocumentsContract.moveDocument(contentResolver,sourceFile.uri,sourceParent.uri,destinationUri)
                }
                if(result.isSuccess && result.getOrNull()!=null)message("Moved successfully to ${destination?.name ?: "selected folder"}.")
                else message("This storage provider does not support moving this item, or the move was denied. Try copy/share from the file manager.")
            }
        }
    }
}
