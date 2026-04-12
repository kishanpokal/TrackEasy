import os
import re

file2 = "c:/Users/kisha/AndroidStudioProjects/TrackEasy/app/src/main/java/com/kishan/trackeasy/auth/ForgotPasswordActivity.kt"
with open(file2, 'r', encoding='utf-8') as f:
    c2 = f.read()

# Fix 1
t2_1 = """                    Text(
                        text = maskEmail(email),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colorScheme.onSurface // EXPLICIT COLOR FIX
                    )"""
r2_1 = """                    Text(
                        text = maskEmail(email),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colorScheme.onSurface // EXPLICIT COLOR FIX
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Please check your junk or spam folder if you don't see it.",
                        fontSize = 12.sp,
                        color = colorScheme.onSurfaceVariant,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )"""

# Instead of re.escape, just use replace:
c2 = c2.replace(t2_1, r2_1)

# Fix 2
t2_2 = re.compile(r'try \{\s*val methods = auth\.fetchSignInMethodsForEmail\(cleaned\)\.await\(\)\.signInMethods[\s\S]*?Toast\.makeText\(context, "Invalid email or lookup failed", Toast\.LENGTH_SHORT\)\.show\(\)\s*\}')
r2_2 = """try {
                                                        val emailDoc = db.collection("emails").document(cleaned).get().await()
                                                        var exists = emailDoc.exists()
                                                        if (!exists) {
                                                            val usersSnap = db.collection("users").whereEqualTo("email", cleaned).limit(1).get().await()
                                                            exists = !usersSnap.isEmpty
                                                        }
                                                        if (!exists) {
                                                            val usersSnap2 = db.collection("users").whereEqualTo("email_lower", cleaned).limit(1).get().await()
                                                            exists = !usersSnap2.isEmpty
                                                        }
                                                        
                                                        if (exists) {
                                                            foundEmail = cleaned
                                                            Log.d("ForgotPass", "Email exists in db: $foundEmail")
                                                        } else {
                                                            Log.d("ForgotPass", "Email NOT registered in db: $cleaned")
                                                            Toast.makeText(context, "No account found with that email", Toast.LENGTH_LONG).show()
                                                        }
                                                    } catch (e: Exception) {
                                                        Log.w("ForgotPass", "Email lookup failed for $cleaned", e)
                                                        Toast.makeText(context, "Invalid email or lookup failed", Toast.LENGTH_SHORT).show()
                                                    }"""
c2 = t2_2.sub(r2_2, c2)

# Fix 3
t2_3 = re.compile(r'val methods = try \{ auth\.fetchSignInMethodsForEmail\(candidate\)\.await\(\)\.signInMethods \} catch \(e: Exception\) \{ null \}[\s\S]*?Toast\.makeText\(context, "Account found but email not registered \(data mismatch\)\.", Toast\.LENGTH_LONG\)\.show\(\)\s*\}\s*\}')
r2_3 = """foundEmail = candidate
                                                                Log.d("ForgotPass", "Username->email found: $foundEmail")"""
c2 = t2_3.sub(r2_3, c2)

with open(file2, 'w', encoding='utf-8') as f:
    f.write(c2)

# SettingsScreens3
file3 = "c:/Users/kisha/AndroidStudioProjects/TrackEasy/app/src/main/java/com/kishan/trackeasy/ui/settings/SettingsScreens3.kt"
with open(file3, 'r', encoding='utf-8') as f:
    c3 = f.read()

c3 = re.sub(r'Toast\.makeText\([\s\S]*?"Verification sent to \$trimmedEmail\. Check your email and login with new address\.",\s*Toast\.LENGTH_LONG\s*\)', 
            'Toast.makeText(context, "Verification sent to $trimmedEmail. Check your inbox and spam folder, then login with new address.", Toast.LENGTH_LONG)', c3)

c3 = re.sub(r'if \(isGoogleUser\)[\s\S]*?"A verification email will be sent to your new address\. You will be logged out and need to sign in again\."[\s\S]*?else[\s\S]*?"You will be logged out after verification is sent\. Check your new email and login with the new address\.",',
            'if (isGoogleUser) "A verification email will be sent to your new address (check spam/junk). You will be logged out and need to sign in again." else "You will be logged out after verification is sent. Check your new email and spam folder, then login with the new address.",', c3)

with open(file3, 'w', encoding='utf-8') as f:
    f.write(c3)

print("fixed file2 and file3")
