/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.aperture.utils

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import org.lineageos.aperture.models.Rotation
import org.lineageos.aperture.models.Transform
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream

class ExifUtils {
    companion object {
        /**
         * Metadata carried over when a photo is re-encoded by [bakeMirroredOrientation].
         */
        private val copiedTags = listOf(
            ExifInterface.TAG_DATETIME,
            ExifInterface.TAG_DATETIME_ORIGINAL,
            ExifInterface.TAG_DATETIME_DIGITIZED,
            ExifInterface.TAG_OFFSET_TIME,
            ExifInterface.TAG_OFFSET_TIME_ORIGINAL,
            ExifInterface.TAG_OFFSET_TIME_DIGITIZED,
            ExifInterface.TAG_SUBSEC_TIME,
            ExifInterface.TAG_SUBSEC_TIME_ORIGINAL,
            ExifInterface.TAG_SUBSEC_TIME_DIGITIZED,
            ExifInterface.TAG_MAKE,
            ExifInterface.TAG_MODEL,
            ExifInterface.TAG_SOFTWARE,
            ExifInterface.TAG_EXPOSURE_TIME,
            ExifInterface.TAG_F_NUMBER,
            ExifInterface.TAG_APERTURE_VALUE,
            ExifInterface.TAG_SHUTTER_SPEED_VALUE,
            ExifInterface.TAG_BRIGHTNESS_VALUE,
            ExifInterface.TAG_EXPOSURE_BIAS_VALUE,
            ExifInterface.TAG_EXPOSURE_PROGRAM,
            ExifInterface.TAG_EXPOSURE_MODE,
            ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY,
            ExifInterface.TAG_FOCAL_LENGTH,
            ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM,
            ExifInterface.TAG_METERING_MODE,
            ExifInterface.TAG_WHITE_BALANCE,
            ExifInterface.TAG_LIGHT_SOURCE,
            ExifInterface.TAG_FLASH,
            ExifInterface.TAG_SCENE_CAPTURE_TYPE,
            ExifInterface.TAG_IMAGE_UNIQUE_ID,
            ExifInterface.TAG_GPS_LATITUDE,
            ExifInterface.TAG_GPS_LATITUDE_REF,
            ExifInterface.TAG_GPS_LONGITUDE,
            ExifInterface.TAG_GPS_LONGITUDE_REF,
            ExifInterface.TAG_GPS_ALTITUDE,
            ExifInterface.TAG_GPS_ALTITUDE_REF,
            ExifInterface.TAG_GPS_TIMESTAMP,
            ExifInterface.TAG_GPS_DATESTAMP,
            ExifInterface.TAG_GPS_PROCESSING_METHOD,
        )

        /**
         * Store a photo that has a mirrored EXIF orientation upright instead: the
         * rotation and the mirroring are applied to the pixels, the JPEG is
         * re-encoded and its metadata copied with a normal orientation. CameraX
         * mirrors front camera photos only through the EXIF orientation (values
         * 2, 4, 5 and 7), which many gallery apps don't understand: they showed
         * mirrored selfies sideways.
         *
         * @param contentResolver Resolver used to read and rewrite the photo
         * @param uri The saved JPEG photo
         * @return true if the photo was rewritten, false if it needed nothing or
         *   could not be read or written (it is then left as it was)
         */
        fun bakeMirroredOrientation(contentResolver: ContentResolver, uri: Uri): Boolean {
            val original = contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: return false
            val exif = ExifInterface(ByteArrayInputStream(original))
            if (!exif.isFlipped) {
                return false
            }
            val orientation = exif.getAttributeInt(
                ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL
            )

            val decoded = BitmapFactory.decodeByteArray(original, 0, original.size)
                ?: return false
            val upright = Bitmap.createBitmap(
                decoded, 0, 0, decoded.width, decoded.height,
                orientationToTransform(orientation).toMatrix(), true
            )
            val encoded = ByteArrayOutputStream().also {
                upright.compress(Bitmap.CompressFormat.JPEG, 95, it)
            }.toByteArray()
            val width = upright.width
            val height = upright.height
            decoded.recycle()
            upright.recycle()
            if (encoded.isEmpty()) {
                return false
            }

            contentResolver.openOutputStream(uri, "wt")?.use { it.write(encoded) } ?: return false
            contentResolver.openFileDescriptor(uri, "rw")?.use { pfd ->
                ExifInterface(pfd.fileDescriptor).apply {
                    copiedTags.forEach { tag ->
                        exif.getAttribute(tag)?.let { setAttribute(tag, it) }
                    }
                    setAttribute(
                        ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL.toString()
                    )
                    setAttribute(ExifInterface.TAG_PIXEL_X_DIMENSION, width.toString())
                    setAttribute(ExifInterface.TAG_PIXEL_Y_DIMENSION, height.toString())
                    saveAttributes()
                }
            }
            return true
        }

        private val orientationMap = mapOf(
            ExifInterface.ORIENTATION_UNDEFINED to Transform.DEFAULT,
            ExifInterface.ORIENTATION_NORMAL to Transform.DEFAULT,
            ExifInterface.ORIENTATION_ROTATE_90 to Transform(Rotation.ROTATION_90, false),
            ExifInterface.ORIENTATION_ROTATE_180 to Transform(Rotation.ROTATION_180, false),
            ExifInterface.ORIENTATION_ROTATE_270 to Transform(Rotation.ROTATION_270, false),
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL to Transform(Rotation.ROTATION_0, true),
            ExifInterface.ORIENTATION_FLIP_VERTICAL to Transform(Rotation.ROTATION_180, true),
            ExifInterface.ORIENTATION_TRANSPOSE to Transform(Rotation.ROTATION_270, true),
            ExifInterface.ORIENTATION_TRANSVERSE to Transform(Rotation.ROTATION_90, true),
        )

        private fun getOrientation(inputStream: InputStream): Int {
            inputStream.mark(Int.MAX_VALUE)
            val orientation =
                ExifInterface(inputStream).getAttributeInt(ExifInterface.TAG_ORIENTATION, 0)
            inputStream.reset()
            return orientation
        }

        private fun orientationToTransform(exifOrientation: Int): Transform {
            return orientationMap.getOrDefault(exifOrientation, Transform.DEFAULT)
        }

        fun getTransform(inputStream: InputStream): Transform {
            return orientationToTransform(getOrientation(inputStream))
        }
    }
}
