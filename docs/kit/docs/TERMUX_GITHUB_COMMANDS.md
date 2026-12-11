# Termux + GitHub Commands

## 1. Install tools
```bash
pkg update -y && pkg upgrade -y
pkg install -y git openjdk-17 curl unzip nano
```
If the project requires a newer JDK/Android Gradle Plugin, install the compatible JDK and set `JAVA_HOME` accordingly. Confirm:
```bash
java -version
git --version
```

## 2. Create project workspace
```bash
mkdir -p ~/CalculatorVault
cd ~/CalculatorVault
```
If Claude has already created the project, do not initialize a second project over it. Work in the existing repository.

## 3. Git initialization
```bash
git init
git branch -M main
cat > .gitignore <<'EOF'
.gradle/
**/build/
local.properties
*.jks
*.keystore
.env
.env.*
.idea/
.DS_Store
captures/
.externalNativeBuild/
.cxx/
EOF
git add .
git commit -m "Initial Calculator Vault project"
```

## 4. Connect GitHub
Create a **private** empty repository named `calculator-vault-android` on GitHub, then:
```bash
git remote add origin https://github.com/YOUR_USERNAME/calculator-vault-android.git
git push -u origin main
```
Replace `YOUR_USERNAME`. Use GitHub authentication/token securely; never paste tokens into source files or commit them.

## 5. Build and test
From the Android project root:
```bash
./gradlew --version
./gradlew clean
./gradlew test
./gradlew lint
./gradlew assembleDebug
```
APK output is normally:
```text
app/build/outputs/apk/debug/app-debug.apk
```
Verify before sharing:
```bash
ls -lh app/build/outputs/apk/debug/
```

## 6. Commit and push updates
```bash
git status
git add .
git commit -m "Implement calculator and encrypted vault features"
git push
```

## 7. Important
- Android SDK/Gradle setup on Termux may require a compatible Android build environment or GitHub Actions. Do not assume every Android Studio SDK component works natively in Termux.
- For reliable APK generation, Claude may configure GitHub Actions to build on an Ubuntu runner.
- Keep keystore files, passwords, recovery keys, API tokens and `local.properties` out of Git.
