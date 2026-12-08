
package com.smoothwallpaper

import android.app.Activity
import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Intent
import android.graphics.*
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.*
import android.content.Context

class MainActivity : Activity() {

    private lateinit var preview: ParallaxPreview
    private lateinit var applyButton: Button
    private lateinit var strengthLabel: TextView

    private val prefs by lazy {
        getSharedPreferences("smooth_wallpaper", MODE_PRIVATE)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.statusBarColor = Color.rgb(13, 16, 24)
        window.navigationBarColor = Color.rgb(13, 16, 24)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(20), dp(20), dp(20))
            setBackgroundColor(Color.rgb(13, 16, 24))
        }

        val title = TextView(this).apply {
            text = "SMOOTH WALLPAPER"
            textSize = 24f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }

        val subtitle = TextView(this).apply {
            text = "Make your photos come alive"
            textSize = 14f
            setTextColor(Color.LTGRAY)
            gravity = Gravity.CENTER
        }

        preview = ParallaxPreview(this)

        val uploadButton = Button(this).apply {
            text = "UPLOAD PHOTO"
            setOnClickListener {
                val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    type = "image/*"
                    addCategory(Intent.CATEGORY_OPENABLE)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                startActivityForResult(intent, 1001)
            }
        }

        strengthLabel = TextView(this).apply {
            text = "Movement strength: 55%"
            textSize = 14f
            setTextColor(Color.WHITE)
        }

        val strength = SeekBar(this).apply {
            max = 100
            progress = 55
            setOnSeekBarChangeListener(
                object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(
                        seekBar: SeekBar?,
                        progress: Int,
                        fromUser: Boolean
                    ) {
                        preview.setStrength(progress / 100f)
                        strengthLabel.text =
                            "Movement strength: $progress%"
                    }

                    override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                    override fun onStopTrackingTouch(seekBar: SeekBar?) {}
                }
            )
        }

        applyButton = Button(this).apply {
            text = "APPLY LIVE WALLPAPER"
            isEnabled = false
            setOnClickListener {
                try {
                    val intent = Intent(
                        WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER
                    ).apply {
                        putExtra(
                            WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,
                            ComponentName(
                                this@MainActivity,
                                ParallaxWallpaperService::class.java
                            )
                        )
                    }
                    startActivity(intent)
                } catch (e: Exception) {
                    Toast.makeText(
                        this@MainActivity,
                        "Couldn't open wallpaper settings",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }

        root.addView(title)
        root.addView(subtitle)

        root.addView(
            preview,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            ).apply {
                topMargin = dp(18)
                bottomMargin = dp(12)
            }
        )

        root.addView(uploadButton)
        root.addView(strengthLabel)
        root.addView(strength)
        root.addView(applyButton)

        setContentView(root)

        val saved = prefs.getString("image_uri", null)
        if (saved != null) {
            loadImage(Uri.parse(saved))
        }
    }

    override fun onActivityResult(
        requestCode: Int,
        resultCode: Int,
        data: Intent?
    ) {
        super.onActivityResult(requestCode, resultCode, data)

        if (requestCode == 1001 && resultCode == RESULT_OK) {
            val uri = data?.data ?: return

            try {
                contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Exception) {}

            prefs.edit().putString("image_uri", uri.toString()).apply()
            loadImage(uri)
        }
    }

    private fun loadImage(uri: Uri) {
        try {
            val bitmap = contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it)
            }

            if (bitmap != null) {
                preview.setBitmap(bitmap)
                applyButton.isEnabled = true
            } else {
                Toast.makeText(this, "Couldn't load this photo", Toast.LENGTH_SHORT).show()
            }
        } catch (e: Exception) {
            Toast.makeText(this, "Couldn't open this photo", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onResume() {
        super.onResume()
        if (::preview.isInitialized) preview.startSensors()
    }

    override fun onPause() {
        if (::preview.isInitialized) preview.stopSensors()
        super.onPause()
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()
}

class ParallaxPreview(context: Context) :
    View(context), SensorEventListener {

    private val manager =
        context.getSystemService(Context.SENSOR_SERVICE) as SensorManager

    private val sensor =
        manager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)

    private val rotation = FloatArray(9)
    private val orientation = FloatArray(3)

    private var bitmap: Bitmap? = null
    private var targetX = 0f
    private var targetY = 0f
    private var currentX = 0f
    private var currentY = 0f
    private var strength = 0.55f

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    init {
        setBackgroundColor(Color.rgb(25, 29, 40))
    }

    fun setBitmap(value: Bitmap) {
        bitmap = value
        invalidate()
    }

    fun setStrength(value: Float) {
        strength = value
        invalidate()
    }

    fun startSensors() {
        sensor?.let {
            manager.registerListener(
                this,
                it,
                SensorManager.SENSOR_DELAY_GAME
            )
        }
    }

    fun stopSensors() {
        manager.unregisterListener(this)
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event?.sensor?.type == Sensor.TYPE_ROTATION_VECTOR) {
            SensorManager.getRotationMatrixFromVector(rotation, event.values)
            SensorManager.getOrientation(rotation, orientation)

            targetX = (orientation[2] / 0.55f).coerceIn(-1f, 1f)
            targetY = (orientation[1] / 0.55f).coerceIn(-1f, 1f)

            postInvalidateOnAnimation()
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        val image = bitmap ?: return

        currentX += (targetX - currentX) * 0.12f
        currentY += (targetY - currentY) * 0.12f

        val scale = maxOf(
            width.toFloat() / image.width,
            height.toFloat() / image.height
        ) * 1.15f

        val w = image.width * scale
        val h = image.height * scale

        val shiftX = currentX * width * 0.045f * strength
        val shiftY = currentY * height * 0.045f * strength

        val destination = RectF(
            (width - w) / 2f + shiftX,
            (height - h) / 2f + shiftY,
            (width + w) / 2f + shiftX,
            (height + h) / 2f + shiftY
        )

        canvas.drawBitmap(image, null, destination, paint)

        if (kotlin.math.abs(targetX - currentX) > 0.002f ||
            kotlin.math.abs(targetY - currentY) > 0.002f) {
            postInvalidateOnAnimation()
        }
    }
}

class ParallaxWallpaperService : android.service.wallpaper.WallpaperService() {

    override fun onCreateEngine(): Engine = ParallaxEngine()

    private inner class ParallaxEngine :
        Engine(), SensorEventListener, android.view.Choreographer.FrameCallback {

        private val manager =
            getSystemService(Context.SENSOR_SERVICE) as SensorManager

        private val sensor =
            manager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)

        private val rotation = FloatArray(9)
        private val orientation = FloatArray(3)

        private var bitmap: Bitmap? = null
        private var targetX = 0f
        private var targetY = 0f
        private var currentX = 0f
        private var currentY = 0f

        private val paint =
            Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        private val choreographer =
            android.view.Choreographer.getInstance()

        private val prefs =
            getSharedPreferences("smooth_wallpaper", MODE_PRIVATE)

        override fun onVisibilityChanged(visible: Boolean) {
            if (visible) start()
            else stop()
        }

        private fun start() {
            if (bitmap == null) {
                val saved = prefs.getString("image_uri", null)
                if (saved != null) {
                    try {
                        bitmap = contentResolver.openInputStream(
                            Uri.parse(saved)
                        )?.use { BitmapFactory.decodeStream(it) }
                    } catch (_: Exception) {}
                }
            }

            sensor?.let {
                manager.registerListener(
                    this,
                    it,
                    SensorManager.SENSOR_DELAY_GAME
                )
            }

            choreographer.removeFrameCallback(this)
            choreographer.postFrameCallback(this)
        }

        private fun stop() {
            manager.unregisterListener(this)
            choreographer.removeFrameCallback(this)
        }

        override fun doFrame(frameTimeNanos: Long) {
            if (!isVisible) return
            drawFrame()
            choreographer.postFrameCallback(this)
        }

        override fun onSensorChanged(event: SensorEvent?) {
            if (event?.sensor?.type == Sensor.TYPE_ROTATION_VECTOR) {
                SensorManager.getRotationMatrixFromVector(rotation, event.values)
                SensorManager.getOrientation(rotation, orientation)

                targetX = (orientation[2] / 0.55f).coerceIn(-1f, 1f)
                targetY = (orientation[1] / 0.55f).coerceIn(-1f, 1f)
            }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

        private fun drawFrame() {
            if (!surfaceHolder.surface.isValid) return

            var canvas: Canvas? = null

            try {
                canvas = surfaceHolder.lockCanvas()
                if (canvas != null) {
                    canvas.drawColor(Color.BLACK)

                    val image = bitmap
                    if (image != null) {
                        currentX += (targetX - currentX) * 0.10f
                        currentY += (targetY - currentY) * 0.10f

                        val scale = maxOf(
                            canvas.width.toFloat() / image.width,
                            canvas.height.toFloat() / image.height
                        ) * 1.15f

                        val w = image.width * scale
                        val h = image.height * scale

                        val shiftX = currentX * canvas.width * 0.045f
                        val shiftY = currentY * canvas.height * 0.045f

                        val destination = RectF(
                            (canvas.width - w) / 2f + shiftX,
                            (canvas.height - h) / 2f + shiftY,
                            (canvas.width + w) / 2f + shiftX,
                            (canvas.height + h) / 2f + shiftY
                        )

                        canvas.drawBitmap(image, null, destination, paint)
                    }
                }
            } catch (_: Exception) {
            } finally {
                if (canvas != null) {
                    try {
                        surfaceHolder.unlockCanvasAndPost(canvas)
                    } catch (_: Exception) {}
                }
            }
        }

        override fun onSurfaceChanged(
            holder: android.view.SurfaceHolder,
            format: Int,
            width: Int,
            height: Int
        ) {
            super.onSurfaceChanged(holder, format, width, height)
            if (isVisible) drawFrame()
        }

        override fun onDestroy() {
            stop()
            super.onDestroy()
        }
    }
}
