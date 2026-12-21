#!/usr/bin/env python3
"""Sign-in hooks for the YouTube 11.01.70 client (com.yotob.eleven, 11_01.apk).

Usage (needs apktool 2.9.3, the Android build-tools, a JDK with jdk.compiler, android.jar):
  1. java -jar apktool.jar d -f -r -o dec 11_01.apk
  2. compile ProxyAuth.java (-source 8 -target 8, -bootclasspath android.jar), run d8 --min-api 14,
     decode the resulting classes.dex with apktool (zip it as an .apk first) and copy
     smali/proxyhook/*.smali to dec/smali_classes2/proxyhook/
  3. python3 patch_client_11_01_signin.py dec
  4. java -jar apktool.jar b dec -o out.apk ; zipalign -p 4 ; apksigner sign --ks debug.keystore

Hooks (class names are this build's obfuscated names; auth layer = interface gmn):
  gmr.a(String,String)   token   -> ProxyAuth.token()    (GET /proxy/token)
  gmr.a(String)V         clear   -> no-op while the proxy token is active
  gmr.b(String)          accounts-> ProxyAuth.accounts() (GET /proxy/account)
  gmu.b(String)          accounts-> same (override for SDK > 22; calls ent.b / GMS provider)
  hka.g()V               "Add account" -> opens the proxy's LoginActivity
"""
import sys, os

TOKEN = """    # proxyhook: token from the YouTube Proxy app
    invoke-static {}, Lproxyhook/ProxyAuth;->token()Ljava/lang/String;

    move-result-object v0

    if-eqz v0, :proxyhook_orig

    return-object v0

    :proxyhook_orig
"""
CLEAR = """    # proxyhook: nothing to clear for the proxy's token
    invoke-static {}, Lproxyhook/ProxyAuth;->active()Z

    move-result v0

    if-eqz v0, :proxyhook_orig

    return-void

    :proxyhook_orig
"""
ACCTS = """    # proxyhook: the proxy's account
    invoke-static {p1}, Lproxyhook/ProxyAuth;->accounts(Ljava/lang/String;)[Landroid/accounts/Account;

    move-result-object v0

    if-eqz v0, :proxyhook_orig

    return-object v0

    :proxyhook_orig
"""
ADD = """    # proxyhook: "add account" opens the proxy's sign-in page
    iget-object v0, p0, Lhka;->f:Landroid/app/Activity;

    invoke-static {v0}, Lproxyhook/ProxyAuth;->startLogin(Landroid/app/Activity;)Z

    move-result v0

    if-eqz v0, :proxyhook_orig

    return-void

    :proxyhook_orig
"""

def patch(path, sig, inject):
    s = open(path).read()
    i = s.index(sig)
    end = s.index(".end method", i)
    if "proxyhook" in s[i:end]:
        print("already patched:", path, sig[:50]); return
    j = s.index("\n", s.index(".locals", i)) + 1
    open(path, "w").write(s[:j] + "\n" + inject + s[j:])
    print("patched:", path, sig[:50])

d = sys.argv[1]
sm = os.path.join(d, "smali")
patch(sm + "/gmr.smali", ".method public final a(Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;", TOKEN)
patch(sm + "/gmr.smali", ".method public final a(Ljava/lang/String;)V", CLEAR)
patch(sm + "/gmr.smali", ".method public b(Ljava/lang/String;)[Landroid/accounts/Account;", ACCTS)
patch(sm + "/gmu.smali", ".method public final b(Ljava/lang/String;)[Landroid/accounts/Account;", ACCTS)
patch(sm + "/hka.smali", ".method public final g()V", ADD)
