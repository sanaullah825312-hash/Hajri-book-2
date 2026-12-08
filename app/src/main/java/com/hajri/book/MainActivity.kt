
package com.hajri.book

import android.app.Activity
import android.app.AlertDialog
import android.app.DatePickerDialog
import android.os.Bundle
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.content.Context
import android.text.InputType
import android.view.Gravity
import android.view.ViewGroup
import android.widget.*
import com.google.firebase.FirebaseException
import com.google.firebase.auth.*
import com.google.firebase.firestore.FirebaseFirestore
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.TimeUnit

class MainActivity : Activity() {

    private lateinit var auth: FirebaseAuth
    private lateinit var db: FirebaseFirestore
    private lateinit var labourContainer: LinearLayout
    private lateinit var monthHeader: TextView

    private var activePhone: String? = null
    private var selectedMonth = monthName(Calendar.getInstance())
    private var verificationId: String? = null
    private var resendToken: PhoneAuthProvider.ForceResendingToken? = null

    private val prefs by lazy {
        getSharedPreferences("hajri_book_data", Context.MODE_PRIVATE)
    }

    private fun monthName(cal: Calendar): String {
        return SimpleDateFormat("MMMM yyyy", Locale.ENGLISH).format(cal.time)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        auth = FirebaseAuth.getInstance()
        db = FirebaseFirestore.getInstance()

        val phone = prefs.getString("logged_phone", null)

        if (auth.currentUser != null && !phone.isNullOrBlank()) {
            activePhone = phone
            showMainScreen()
            syncCloud()
        } else {
            showLoginScreen()
        }
    }

    private fun msg(s: String) {
        Toast.makeText(this, s, Toast.LENGTH_LONG).show()
    }

    private fun normalizePhone(raw: String): String {
        val digits = raw.filter { it.isDigit() }
        return when {
            digits.length == 10 -> "+91$digits"
            raw.trim().startsWith("+") &&
                digits.length in 11..15 -> "+$digits"
            else -> ""
        }
    }

    private fun button(textValue: String, color: String): Button {
        return Button(this).apply {
            text = textValue
            textSize = 13f
            isAllCaps = false
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                cornerRadius = 18f
                setColor(Color.parseColor(color))
            }
            setPadding(12, 8, 12, 8)
        }
    }

    // LOGIN SCREEN

    private fun showLoginScreen() {

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(32, 40, 32, 40)
            setBackgroundColor(Color.rgb(244, 246, 249))
        }

        root.addView(TextView(this).apply {
            text = "HAJRI BOOK"
            textSize = 30f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.rgb(20, 83, 45))
            gravity = Gravity.CENTER
        })

        root.addView(TextView(this).apply {
            text = "Labour Attendance & Salary Manager"
            textSize = 14f
            gravity = Gravity.CENTER
            setTextColor(Color.DKGRAY)
            setPadding(0, 12, 0, 30)
        })

        root.addView(button("LOGIN WITH OTP", "#14532D").apply {
            layoutParams = LinearLayout.LayoutParams(
                -1, -2
            ).apply {
                bottomMargin = 14
            }
            setOnClickListener {
                showOtpDialog(false)
            }
        })

        root.addView(button("NEW REGISTER", "#0284C7").apply {
            layoutParams = LinearLayout.LayoutParams(-1, -2)
            setOnClickListener {
                showOtpDialog(true)
            }
        })

        setContentView(root)
    }

    // OTP LOGIN / REGISTER

    private fun showOtpDialog(register: Boolean) {

        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(28, 10, 28, 5)
        }

        val phoneInput = EditText(this).apply {
            hint = "Mobile Number"
            inputType = InputType.TYPE_CLASS_PHONE
        }

        val otpInput = EditText(this).apply {
            hint = "6 Digit OTP"
            inputType = InputType.TYPE_CLASS_NUMBER
        }

        box.addView(phoneInput)
        box.addView(otpInput)

        val dialog = AlertDialog.Builder(this)
            .setTitle(if (register) "New Registration" else "Login")
            .setMessage("Mobile number enter karein aur SEND OTP dabayein.")
            .setView(box)
            .setPositiveButton("VERIFY", null)
            .setNeutralButton("SEND OTP", null)
            .setNegativeButton("CANCEL", null)
            .create()

        dialog.setOnShowListener {

            dialog.getButton(AlertDialog.BUTTON_NEUTRAL)
                .setOnClickListener {

                    val phone = normalizePhone(
                        phoneInput.text.toString()
                    )

                    if (phone.isBlank()) {
                        msg("Valid mobile number daalein")
                    } else {
                        sendOtp(phone)
                    }
                }

            dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener {

                    val phone = normalizePhone(
                        phoneInput.text.toString()
                    )

                    val otp = otpInput.text.toString().trim()
                    val id = verificationId

                    if (phone.isBlank()) {
                        msg("Mobile number sahi nahi hai")
                    } else if (id.isNullOrBlank() || otp.length != 6) {
                        msg("Pehle OTP bhejein aur 6 digit OTP daalein")
                    } else {
                        val credential =
                            PhoneAuthProvider.getCredential(id, otp)

                        loginWithCredential(
                            phone,
                            credential,
                            register
                        )

                        dialog.dismiss()
                    }
                }
        }

        dialog.show()
    }

    private fun sendOtp(phone: String) {

        msg("$phone par OTP bheja ja raha hai")

        val options = PhoneAuthOptions.newBuilder(auth)
            .setPhoneNumber(phone)
            .setTimeout(60L, TimeUnit.SECONDS)
            .setActivity(this)
            .setCallbacks(
                object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {

                    override fun onVerificationCompleted(
                        credential: PhoneAuthCredential
                    ) {
                        msg("OTP automatically verify ho gaya")
                    }

                    override fun onVerificationFailed(
                        e: FirebaseException
                    ) {
                        msg("OTP Error: ${e.localizedMessage}")
                    }

                    override fun onCodeSent(
                        id: String,
                        token: PhoneAuthProvider.ForceResendingToken
                    ) {
                        verificationId = id
                        resendToken = token
                        msg("OTP sent! SMS check karein.")
                    }
                }
            )

        resendToken?.let {
            options.setForceResendingToken(it)
        }

        PhoneAuthProvider.verifyPhoneNumber(options.build())
    }

    private fun loginWithCredential(
        phone: String,
        credential: PhoneAuthCredential,
        register: Boolean
    ) {

        auth.signInWithCredential(credential)
            .addOnCompleteListener(this) { task ->

                if (!task.isSuccessful) {
                    msg("OTP verification failed: ${task.exception?.localizedMessage}")
                    return@addOnCompleteListener
                }

                val ref = db.collection("hajri_users")
                    .document(phone)

                ref.get()
                    .addOnSuccessListener { doc ->

                        if (register && doc.exists()) {
                            auth.signOut()
                            msg("Account already exists. Login karein.")
                            showLoginScreen()
                            return@addOnSuccessListener
                        }

                        if (!register && !doc.exists()) {
                            auth.signOut()
                            msg("Account nahi mila. Pehle register karein.")
                            showLoginScreen()
                            return@addOnSuccessListener
                        }

                        if (register) {

                            val data = hashMapOf<String, Any>(
                                "phone" to phone,
                                "laboursJson" to "[]",
                                "updatedAt" to System.currentTimeMillis()
                            )

                            ref.set(data)
                                .addOnSuccessListener {
                                    finishLogin(phone)
                                }
                                .addOnFailureListener {
                                    msg("Registration error: ${it.localizedMessage}")
                                }

                        } else {

                            val json =
                                doc.getString("laboursJson") ?: "[]"

                            prefs.edit()
                                .putString("labours_$phone", json)
                                .apply()

                            finishLogin(phone)
                        }
                    }
                    .addOnFailureListener {
                        auth.signOut()
                        msg("Cloud error: ${it.localizedMessage}")
                        showLoginScreen()
                    }
            }
    }

    private fun finishLogin(phone: String) {

        activePhone = phone

        prefs.edit()
            .putString("logged_phone", phone)
            .apply()

        showMainScreen()
        syncCloud()

        msg("Login successful!")
    }

    // CLOUD SYNC

    private fun syncCloud() {

        val phone = activePhone ?: return

        db.collection("hajri_users")
            .document(phone)
            .get()
            .addOnSuccessListener { doc ->

                if (doc.exists()) {

                    val json =
                        doc.getString("laboursJson") ?: "[]"

                    prefs.edit()
                        .putString("labours_$phone", json)
                        .apply()

                    if (::labourContainer.isInitialized) {
                        refreshLabours()
                    }
                }
            }
            .addOnFailureListener {
                msg("Cloud sync error: ${it.localizedMessage}")
            }
    }

    private fun getLabours(): JSONArray {

        val phone = activePhone ?: return JSONArray()

        return try {
            JSONArray(
                prefs.getString("labours_$phone", "[]") ?: "[]"
            )
        } catch (e: Exception) {
            JSONArray()
        }
    }

    private fun saveLabours(array: JSONArray) {

        val phone = activePhone ?: return
        val json = array.toString()

        prefs.edit()
            .putString("labours_$phone", json)
            .apply()

        val data = hashMapOf<String, Any>(
            "phone" to phone,
            "laboursJson" to json,
            "updatedAt" to System.currentTimeMillis()
        )

        db.collection("hajri_users")
            .document(phone)
            .set(data)
            .addOnFailureListener {
                msg("Cloud save error: ${it.localizedMessage}")
            }
    }

    // MAIN SCREEN

    private fun showMainScreen() {

        val phone = activePhone ?: return

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(244, 246, 249))
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(22, 24, 22, 20)
            setBackgroundColor(Color.rgb(20, 83, 45))
        }

        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        top.addView(TextView(this).apply {
            text = "HAJRI BOOK"
            textSize = 24f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        })

        top.addView(TextView(this).apply {
            text = "LOGOUT"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.YELLOW)
            setPadding(10, 10, 5, 10)

            setOnClickListener {
                auth.signOut()
                prefs.edit()
                    .remove("logged_phone")
                    .apply()

                activePhone = null
                showLoginScreen()
            }
        })

        header.addView(top)

        header.addView(TextView(this).apply {
            text = "Account: $phone"
            textSize = 12f
            setTextColor(Color.LTGRAY)
            setPadding(0, 8, 0, 5)
        })

        monthHeader = TextView(this).apply {
            text = "Month: $selectedMonth"
            textSize = 16f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            setPadding(0, 5, 0, 12)
        }

        header.addView(monthHeader)

        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }

        actions.addView(button("+ ADD LABOUR", "#F59E0B").apply {
            setTextColor(Color.BLACK)
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
                .apply { rightMargin = 6 }

            setOnClickListener {
                showLabourDialog(null, -1)
            }
        })

        actions.addView(button("CHANGE MONTH", "#334155").apply {
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
                .apply { leftMargin = 6 }

            setOnClickListener {
                showMonthPicker()
            }
        })

        header.addView(actions)
        root.addView(header)

        val scroll = ScrollView(this)

        labourContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(16, 16, 16, 30)
        }

        scroll.addView(labourContainer)

        root.addView(
            scroll,
            LinearLayout.LayoutParams(-1, 0, 1f)
        )

        setContentView(root)

        refreshLabours()
    }

    // ADD / EDIT LABOUR

    private fun showLabourDialog(
        existing: JSONObject?,
        index: Int
    ) {

        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 8, 24, 4)
        }

        val name = EditText(this).apply {
            hint = "Labour Name"
            setText(existing?.optString("name", "") ?: "")
        }

        val rate = EditText(this).apply {
            hint = "Daily Wage ₹"
            inputType =
                InputType.TYPE_CLASS_NUMBER or
                InputType.TYPE_NUMBER_FLAG_DECIMAL

            if (existing != null) {
                setText(existing.optDouble("rate").toString())
            }
        }

        box.addView(name)
        box.addView(rate)

        AlertDialog.Builder(this)
            .setTitle(
                if (existing == null) "Add Labour"
                else "Edit Labour"
            )
            .setView(box)
            .setPositiveButton("SAVE") { _, _ ->

                val labourName =
                    name.text.toString().trim()

                val dailyRate =
                    rate.text.toString().toDoubleOrNull() ?: 0.0

                if (labourName.isBlank() || dailyRate <= 0) {
                    msg("Name aur valid daily wage daalein")
                    return@setPositiveButton
                }

                val all = getLabours()

                if (existing == null) {

                    val newLabour = JSONObject().apply {
                        put("id", System.currentTimeMillis().toString())
                        put("name", labourName)
                        put("rate", dailyRate)
                        put("entries", JSONArray())
                    }

                    all.put(newLabour)

                } else if (index in 0 until all.length()) {

                    val obj = all.getJSONObject(index)
                    obj.put("name", labourName)
                    obj.put("rate", dailyRate)
                }

                saveLabours(all)
                refreshLabours()
            }
            .setNegativeButton("CANCEL", null)
            .show()
    }

    // MONTH SELECTOR

    private fun showMonthPicker() {

        val cal = Calendar.getInstance()

        DatePickerDialog(
            this,
            { _, year, month, _ ->

                cal.set(Calendar.YEAR, year)
                cal.set(Calendar.MONTH, month)

                selectedMonth = monthName(cal)
                monthHeader.text = "Month: $selectedMonth"

                refreshLabours()
            },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            1
        ).show()
    }

    // MARK ATTENDANCE

    private fun markAttendance(index: Int) {

        val all = getLabours()

        if (index !in 0 until all.length()) return

        val labour = all.getJSONObject(index)

        val cal = Calendar.getInstance()

        DatePickerDialog(
            this,
            { _, year, month, day ->

                val dateCal = Calendar.getInstance()
                dateCal.set(year, month, day)

                val date = SimpleDateFormat(
                    "yyyy-MM-dd",
                    Locale.ENGLISH
                ).format(dateCal.time)

                val choices = arrayOf(
                    "Present - Full Day",
                    "Half Day",
                    "Absent"
                )

                AlertDialog.Builder(this)
                    .setTitle("Attendance: ${labour.optString("name")}")
                    .setItems(choices) { _, which ->

                        val entries =
                            labour.optJSONArray("entries") ?: JSONArray()

                        val updated = JSONArray()

                        for (i in 0 until entries.length()) {
                            val entry = entries.getJSONObject(i)

                            if (entry.optString("date") != date) {
                                updated.put(entry)
                            }
                        }

                        val days = when (which) {
                            0 -> 1.0
                            1 -> 0.5
                            else -> 0.0
                        }

                        updated.put(JSONObject().apply {
                            put("date", date)
                            put("days", days)
                        })

                        labour.put("entries", updated)

                        saveLabours(all)
                        refreshLabours()

                        msg("Attendance saved")
                    }
                    .show()

     