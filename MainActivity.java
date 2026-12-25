package app.musick;

import android.Manifest;
import android.app.Activity;
import android.content.ContentUris;
import android.content.Intent;
import android.provider.Settings;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import android.util.Size;
import android.view.Window;
import android.webkit.*;
import java.io.*;
import org.json.*;

public class MainActivity extends Activity {
  private WebView w;

  private String perm() {
    return Build.VERSION.SDK_INT >= 33 ? Manifest.permission.READ_MEDIA_AUDIO : Manifest.permission.READ_EXTERNAL_STORAGE;
  }

  @Override protected void onCreate(Bundle b) {
    super.onCreate(b);
    requestWindowFeature(Window.FEATURE_NO_TITLE);
    w = new WebView(this);
    w.getSettings().setJavaScriptEnabled(true);
    w.getSettings().setDomStorageEnabled(true);
    w.getSettings().setMediaPlaybackRequiresUserGesture(false);
    w.addJavascriptInterface(new Object() {
      @JavascriptInterface public void ask() {
        runOnUiThread(() -> requestPermissions(new String[]{perm()}, 2));
      }
      @JavascriptInterface public String songs() {
        if (checkSelfPermission(perm()) != PackageManager.PERMISSION_GRANTED) return null;
        JSONArray all = new JSONArray();
        String[] cols = {"_id", "title", "artist", "album_id", "_display_name"};
        try (Cursor c = getContentResolver().query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, cols, "is_music != 0 OR _display_name LIKE '%.mp3'", null, "title COLLATE NOCASE")) {
          while (c != null && c.moveToNext()) {
            all.put(new JSONObject().put("id", c.getLong(0)).put("title", c.getString(1))
                .put("artist", c.getString(2)).put("album", c.getLong(3)).put("file", c.getString(4)));
          }
        } catch (Throwable e) {
          try { return new JSONObject().put("error", e.toString()).toString(); } catch (JSONException x) { return "[]"; }
        }
        return all.toString();
      }
    }, "MuSick");
    w.setWebViewClient(new WebViewClient() {
      @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
        Uri u = r.getUrl();
        if (!"musick.local".equals(u.getHost())) return null;
        try {
          String p = u.getPath();
          if (p.equals("/index.html")) return new WebResourceResponse("text/html", "utf-8", getAssets().open("index.html"));
          long id = Long.parseLong(u.getLastPathSegment());
          if (p.startsWith("/song/")) {
            Uri song = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id);
            return new WebResourceResponse("audio/mpeg", null, getContentResolver().openInputStream(song));
          }
          Uri album = ContentUris.withAppendedId(MediaStore.Audio.Albums.EXTERNAL_CONTENT_URI, id);
          ByteArrayOutputStream o = new ByteArrayOutputStream();
          getContentResolver().loadThumbnail(album, new Size(512, 512), null).compress(Bitmap.CompressFormat.PNG, 100, o);
          return new WebResourceResponse("image/png", null, new ByteArrayInputStream(o.toByteArray()));
        } catch (Exception e) {
          return new WebResourceResponse("text/plain", "utf-8", new ByteArrayInputStream(new byte[0]));
        }
      }
    });
    getWindow().setStatusBarColor(0xFF000000);
    getWindow().setNavigationBarColor(0xFF000000);
    setContentView(w);
    w.loadUrl("https://musick.local/index.html");
  }

  @Override public void onRequestPermissionsResult(int req, String[] p, int[] res) {
    if (res.length == 0) return;
    if (res[0] == PackageManager.PERMISSION_GRANTED) w.evaluateJavascript("scan()", null);
    else if (!shouldShowRequestPermissionRationale(perm()))
      startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName())));
  }

  @Override protected void onResume() {
    super.onResume();
    w.evaluateJavascript("window.scan && scan()", null);
  }

  @Override public void onBackPressed() {
    w.evaluateJavascript("back()", open -> { if (!"true".equals(open)) finish(); });
  }

}
