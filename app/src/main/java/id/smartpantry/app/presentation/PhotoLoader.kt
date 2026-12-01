package id.smartpantry.app.presentation

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import id.smartpantry.domain.UnsupportedPhotoFormatException
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

/** Kegagalan membaca foto; teksnya dipilih sesuai bahasa dari [UiError]. */
class PhotoReadException(val error: UiError): Exception(error.name)

object PhotoLoader {
    fun load(context: Context, uri: Uri): Bitmap {
        val resolver=context.contentResolver
        // Tabel 4.2 M1: hanya image/jpeg dan image/png yang diteruskan ke prapemrosesan.
        if(resolver.getType(uri) !in setOf("image/jpeg","image/png")) throw UnsupportedPhotoFormatException()
        // Bounded read prevents loading an arbitrarily large attachment into memory.
        val bytes=resolver.openInputStream(uri)?.use { stream ->
            val result=ByteArrayOutputStream()
            val chunk=ByteArray(8192)
            while(result.size()<=20*1024*1024) {
                val count=stream.read(chunk,0,minOf(chunk.size,20*1024*1024+1-result.size()))
                if(count<0) break
                result.write(chunk,0,count)
            }
            result.toByteArray()
        }
            ?: throw PhotoReadException(UiError.PHOTO_OPEN)
        if(bytes.size>20*1024*1024) throw PhotoReadException(UiError.PHOTO_TOO_LARGE)
        val bounds=BitmapFactory.Options().apply { inJustDecodeBounds=true }
        BitmapFactory.decodeByteArray(bytes,0,bytes.size,bounds)
        if(bounds.outWidth<=0 || bounds.outHeight<=0) throw PhotoReadException(UiError.PHOTO_CORRUPT)
        var sample=1
        while(maxOf(bounds.outWidth,bounds.outHeight)/sample>1600) sample*=2
        val bitmap=BitmapFactory.decodeByteArray(bytes,0,bytes.size,
            BitmapFactory.Options().apply { inSampleSize=sample; inPreferredConfig=Bitmap.Config.ARGB_8888 })
            ?: throw PhotoReadException(UiError.PHOTO_UNREADABLE)
        val exif=ExifInterface(ByteArrayInputStream(bytes))
        val matrix=Matrix().apply {
            if(exif.isFlipped) postScale(-1f,1f)
            postRotate(exif.rotationDegrees.toFloat())
        }
        if(matrix.isIdentity) return bitmap
        return Bitmap.createBitmap(bitmap,0,0,bitmap.width,bitmap.height,matrix,true).also { if(it!==bitmap) bitmap.recycle() }
    }
    fun orientCamera(bitmap: Bitmap, degrees: Int): Bitmap {
        val rotated=if(degrees==0) bitmap else Bitmap.createBitmap(bitmap,0,0,bitmap.width,bitmap.height,
            Matrix().apply { postRotate(degrees.toFloat()) },true).also { if(it!==bitmap) bitmap.recycle() }
        val max=maxOf(rotated.width,rotated.height)
        return if(max<=1600) rotated else Bitmap.createScaledBitmap(rotated,
            (rotated.width*1600f/max).toInt(),(rotated.height*1600f/max).toInt(),true)
            .also { if(it!==rotated) rotated.recycle() }
    }
}
