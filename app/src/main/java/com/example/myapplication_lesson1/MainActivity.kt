package com.example.myapplication_lesson1

import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import android.provider.MediaStore
import android.util.Base64
import android.util.Log
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.example.myapplication_lesson1.databinding.ActivityMainBinding
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.ByteArrayOutputStream
import java.io.IOException
import android.widget.Toast
import com.google.android.gms.location.LocationServices
import android.location.Geocoder
import java.util.Locale
import android.Manifest
import android.content.pm.PackageManager
import androidx.core.app.ActivityCompat

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var fusedLocationClient: com.google.android.gms.location.FusedLocationProviderClient
    private var base64Image: String = ""

    // --- カメラ撮影の処理 ---
    private val getCameraImage = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == RESULT_OK) {
            val bitmap = result.data?.extras?.get("data") as? Bitmap
            if (bitmap != null) {
                binding.imageView.setImageBitmap(bitmap)
                val outputStream = ByteArrayOutputStream()
                bitmap.compress(Bitmap.CompressFormat.JPEG, 70, outputStream)
                val byteArray = outputStream.toByteArray()
                // 送信エラーを防ぐためNO_WRAPを指定
                base64Image = Base64.encodeToString(byteArray, Base64.NO_WRAP)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)

        // 起動時に住所を取得
        fetchLocationAndAddress()

        // --- 写真を撮るボタン ---
        binding.buttonCamera.setOnClickListener {
            val intent = Intent(MediaStore.ACTION_IMAGE_CAPTURE)
            getCameraImage.launch(intent)
        }

        // --- 市役所に送るボタン ---
        binding.buttonSend.setOnClickListener {
            val currentAddress = binding.textLocation.text.toString()

            if (base64Image.isEmpty()) {
                Toast.makeText(this, "写真を撮影してください", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            // アドレスを抜いたシンプルなJSON
            val json = """
            {
                "address": "$currentAddress",
                "image": "$base64Image"
            }
            """.trimIndent()

            sendToGas(json)
        }
    }

    private fun fetchLocationAndAddress() {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.ACCESS_FINE_LOCATION), 100)
            return
        }

        fusedLocationClient.lastLocation.addOnSuccessListener { location ->
            if (location != null) {
                try {
                    val geocoder = Geocoder(this, Locale.JAPAN)
                    val addresses = geocoder.getFromLocation(location.latitude, location.longitude, 1)
                    if (addresses != null && addresses.isNotEmpty()) {
                        // --- 修正後：日本と郵便番号を消す ---
                        var fullAddress = addresses[0].getAddressLine(0)

// 「日本、」や「〒」から始まる数字の部分を消して、スッキリさせる
                        val cleanAddress = fullAddress
                            .replace("日本、", "")             // 「日本、」を消す
                            .replace(Regex("〒[0-9]{3}-[0-9]{4}"), "") // 「〒000-0000」のパターンを消す
                            .trim() // 前後の余計な空白を消す

                        binding.textLocation.text = cleanAddress
                    }
                } catch (e: Exception) {
                    Log.e("MY_APP", "住所変換エラー: ${e.message}")
                }
            }
        }
    }

    private fun sendToGas(json: String) {
        val url = "https://script.google.com/macros/s/AKfycbyjCCUH_xP2UFUML-9xbuajxzHPaAEHBw22KfpIingkj-sEF6RifFvVwu8FJiVGjaOI/exec"
        val client = OkHttpClient()
        val body = json.toRequestBody("application/json; charset=utf-8".toMediaType())
        val request = Request.Builder().url(url).post(body).build()

        client.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                runOnUiThread { Toast.makeText(this@MainActivity, "通信失敗", Toast.LENGTH_SHORT).show() }
            }
            override fun onResponse(call: Call, response: Response) {
                runOnUiThread {
                    if (response.isSuccessful) {
                        Toast.makeText(this@MainActivity, "送信成功！", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        })
    }
}

