package com.example.data.cloud

import android.util.Log
import com.example.domain.ValidationException
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.FirebaseFirestoreException.Code
import kotlinx.coroutines.TimeoutCancellationException
import java.io.IOException

/** A cloud operation failed. [message] is Vietnamese and safe to show. */
class CloudException(override val message: String, val retryable: Boolean, cause: Throwable? = null) :
    Exception(message, cause)

/** Maps any failure to something the user can act on. Never logs account data. */
fun Throwable.toCloudException(): CloudException {
    val chain = generateSequence(this) { it.cause }.take(10).toList()
    chain.filterIsInstance<CloudException>().firstOrNull()?.let { return it }
    chain.filterIsInstance<ValidationException>().firstOrNull()?.let { return CloudException(it.message, false, this) }
    val code = chain.filterIsInstance<FirebaseFirestoreException>().firstOrNull()?.code
    Log.w("Cloud", "Cloud operation failed: code=$code type=${this::class.java.simpleName}")
    return when {
        code == Code.PERMISSION_DENIED -> CloudException(
            "Máy chủ từ chối dữ liệu (PERMISSION_DENIED). Firestore Rules có thể chưa được cập nhật cho phiên bản này.",
            retryable = false, cause = this
        )
        code == Code.UNAUTHENTICATED -> CloudException("Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.", false, this)
        code == Code.NOT_FOUND -> CloudException("Không tìm thấy cơ sở dữ liệu Firestore đã cấu hình cho ứng dụng.", false, this)
        code == Code.RESOURCE_EXHAUSTED -> CloudException("Đã hết hạn mức Firestore trong ngày. Vui lòng thử lại sau.", true, this)
        code == Code.UNAVAILABLE || code == Code.DEADLINE_EXCEEDED || code == Code.ABORTED ||
            chain.any { it is TimeoutCancellationException || it is IOException || it is FirebaseNetworkException } ->
            CloudException("Không kết nối được máy chủ. Kiểm tra mạng rồi thử lại.", true, this)
        else -> CloudException("Thao tác đám mây thất bại (${code ?: this::class.java.simpleName}).", false, this)
    }
}
