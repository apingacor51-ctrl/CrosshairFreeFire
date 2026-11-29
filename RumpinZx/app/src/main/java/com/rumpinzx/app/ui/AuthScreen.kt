package com.rumpinzx.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rumpinzx.app.AppViewModel

@Composable
fun AuthScreen(vm: AppViewModel) {
    val context = LocalContext.current
    var register by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    val canSubmit = email.contains("@") && password.length >= 6 && (!register || name.isNotBlank()) && !vm.authLoading

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("RumpinZx", fontSize = 40.sp, fontWeight = FontWeight.Black, color = Neon)
        Text("Musik legal, tanpa batas", color = TextDim)
        Spacer(Modifier.height(32.dp))

        if (register) {
            OutlinedTextField(name, { name = it }, label = { Text("Nama") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(12.dp))
        }
        OutlinedTextField(
            email, { email = it }, label = { Text("Email") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            password, { password = it }, label = { Text("Password (min. 6 karakter)") }, singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), modifier = Modifier.fillMaxWidth()
        )
        vm.authError?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 8.dp)) }
        Spacer(Modifier.height(20.dp))

        Button(
            onClick = { if (register) vm.register(name, email, password) else vm.login(email, password) },
            enabled = canSubmit, modifier = Modifier.fillMaxWidth().height(50.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Neon, contentColor = Color.Black)
        ) {
            if (vm.authLoading) CircularProgressIndicator(Modifier.size(22.dp), color = Color.Black, strokeWidth = 2.dp)
            else Text(if (register) "Daftar" else "Masuk", fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(12.dp))
        OutlinedButton(
            onClick = { vm.googleLogin(context) }, enabled = !vm.authLoading,
            modifier = Modifier.fillMaxWidth().height(50.dp)
        ) { Text("Lanjutkan dengan Google") }

        Spacer(Modifier.height(12.dp))
        TextButton(onClick = { register = !register; vm.authError = null }) {
            Text(if (register) "Sudah punya akun? Masuk" else "Belum punya akun? Daftar", color = Neon)
        }
        if (!register) TextButton(onClick = { vm.resetPassword(email) }) { Text("Lupa password?", color = TextDim) }
    }
}
