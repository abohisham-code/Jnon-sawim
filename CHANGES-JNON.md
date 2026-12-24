# Jnon build of Sawim NE (based on gerc99/SawimNE)

- Image + voice messages in the SyriaTalk format (ru/sawim/modules/syria/*): chat menu -> "إرسال صورة" / "تسجيل رسالة صوتية".
- Incoming <file>/<typefile> messages are shown as an inline image (Glide) or a tappable voice link (in-app player).
- Name, icon, splash (window background) and applicationId com.jnonlove.sy.
- Removed the dead Fabric plugin (its Maven repo is offline). Build: GitHub Actions (.github/workflows/build.yml), debug-signed APK.
- Untested on a device. Outgoing message body = the download link (so clients without media support still see it).
