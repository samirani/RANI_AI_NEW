package com.rani.ai;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.speech.tts.TextToSpeech;
import java.util.List;
import java.util.Locale;

public class DictionaryActivity extends Activity {
    private static final int BG=Color.rgb(10,16,31), PANEL=Color.rgb(23,33,55), TEAL=Color.rgb(31,205,190);
    private EditText queryInput; private TextView status, results; private ProgressBar progress;
    private Button downloadButton, pauseButton, directionButton; private boolean reverse=false; private TextToSpeech tts; private boolean ttsReady=false;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state); reverse=getPreferences(MODE_PRIVATE).getBoolean("reverse",false);
        tts = new TextToSpeech(this, statusCode -> { if (statusCode == TextToSpeech.SUCCESS) { ttsReady = true; setTtsLanguage(); } });
        buildUi(); refreshStatus();
    }
    private void buildUi() {
        LinearLayout root=new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL); root.setPadding(dp(16),dp(14),dp(16),dp(14)); root.setBackgroundColor(BG);
        TextView title=text("دیکشنری انگلیسی ⇄ فارسی",21,Color.WHITE,true); root.addView(title);
        root.addView(text("164,524 مدخل • دانلود جداگانه • جست‌وجوی آفلاین",12,0xffb7c8dc,false),params(-1,-2,0,5,0,12));
        LinearLayout card=panel(); card.addView(text("مدیریت دیکشنری",16,Color.WHITE,true));
        status=text("",12,0xffc7d4e5,false); status.setPadding(0,dp(7),0,dp(7)); card.addView(status);
        progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal); progress.setMax(100); card.addView(progress,params(-1,dp(8),0,2,0,9));
        downloadButton=button("دانلود دیکشنری • حدود ۱۸ مگابایت",TEAL,BG); downloadButton.setOnClickListener(v->beginDownload()); card.addView(downloadButton,params(-1,dp(44),0,2,0,5));
        pauseButton=button("توقف دانلود",0xff9a4545,Color.WHITE); pauseButton.setOnClickListener(v->{DictionaryManager.pauseDownload();status.setText("درخواست توقف ارسال شد؛ فایل برای ادامه نگه داشته می‌شود.");}); card.addView(pauseButton,params(-1,dp(40),0,2,0,5));
        Button delete=button("حذف دیکشنری دانلودشده",0xff754040,Color.WHITE); delete.setOnClickListener(v->{boolean ok=DictionaryManager.deleteDictionary(this);status.setText(ok?"دیکشنری حذف شد.":"حذف کامل انجام نشد.");refreshStatus();}); card.addView(delete,params(-1,dp(40),0,2,0,0));
        root.addView(card,params(-1,-2,0,0,0,14));

        LinearLayout searchCard=panel(); searchCard.addView(text("جست‌وجو و ترجمه",16,Color.WHITE,true));
        directionButton=button("",0xff2b4261,Color.WHITE); directionButton.setOnClickListener(v->{reverse=!reverse;getPreferences(MODE_PRIVATE).edit().putBoolean("reverse",reverse).apply();updateDirection();}); searchCard.addView(directionButton,params(-1,dp(42),0,8,0,7));
        queryInput=new EditText(this); queryInput.setSingleLine(true); queryInput.setTextSize(16); queryInput.setTextColor(Color.WHITE); queryInput.setHintTextColor(0xff9aaac0);
        queryInput.setHint("کلمه یا عبارت را وارد کن"); queryInput.setPadding(dp(12),dp(8),dp(12),dp(8)); queryInput.setBackground(round(0xff25334c,12)); searchCard.addView(queryInput,params(-1,dp(48),0,2,0,7));
        Button search=button("جست‌وجو / Search",TEAL,BG); search.setOnClickListener(v->search()); searchCard.addView(search,params(-1,dp(44),0,2,0,5));
        Button speak=button("پخش تلفظ / Speak",0xff2b4261,Color.WHITE); speak.setOnClickListener(v->speakQuery()); searchCard.addView(speak,params(-1,dp(40),0,2,0,8)); root.addView(searchCard,params(-1,-2,0,0,0,12));
        ScrollView scroll=new ScrollView(this); results=text("برای جست‌وجو، دیکشنری را دانلود کن.",15,Color.WHITE,false); results.setPadding(dp(14),dp(14),dp(14),dp(14)); results.setBackground(round(PANEL,14)); scroll.addView(results); root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        Button back=button("بازگشت",0xff2b4261,Color.WHITE); back.setOnClickListener(v->finish()); root.addView(back,params(-1,dp(42),0,10,0,0));
        setContentView(root); updateDirection();
    }
    private void updateDirection() {
        setTtsLanguage();
        directionButton.setText(reverse?"فارسی به انگلیسی  ⇄  Persian → English":"انگلیسی به فارسی  ⇄  English → Persian");
        queryInput.setHint(reverse?"کلمه یا عبارت فارسی را وارد کن":"Enter an English word or phrase");
    }
    private void setTtsLanguage() { if (tts == null || !ttsReady) return; try { tts.setLanguage(reverse ? new Locale("fa","IR") : Locale.ENGLISH); } catch (Exception ignored) { } }
    private void speakQuery() {
        String value=queryInput.getText().toString().trim(); if(value.isEmpty()) return;
        if(tts==null || !ttsReady) { status.setText("موتور گفتار گوشی هنوز آماده نیست."); return; }
        setTtsLanguage(); tts.speak(value,TextToSpeech.QUEUE_FLUSH,null,"RANI_DICT_TTS");
    }
    private void beginDownload() {
        downloadButton.setEnabled(false); pauseButton.setEnabled(true); status.setText("در حال دانلود... در صورت توقف می‌توانی ادامه بدهی.");
        DictionaryManager.startDownload(this,new DictionaryManager.DownloadListener(){
            @Override public void onProgress(int p,long done,long total){runOnUiThread(()->{progress.setProgress(p);status.setText("دانلود: "+p+"% • "+mb(done)+" / "+mb(total)+" MB");});}
            @Override public void onComplete(boolean ok,String message){runOnUiThread(()->{downloadButton.setEnabled(true);downloadButton.setText(ok?"دیکشنری نصب شده است":"ادامه / تلاش دوباره برای دانلود");status.setText(message);refreshStatus();});}
        });
    }
    private void search() {
        String q=queryInput.getText().toString().trim(); if(q.isEmpty())return;
        if(!DictionaryManager.isDownloaded(this)){results.setText("ابتدا دیکشنری را دانلود کن. / Download the dictionary first.");return;}
        results.setText("در حال جست‌وجو...");
        new Thread(()->{List<String> found=DictionaryManager.search(this,q,reverse,40);runOnUiThread(()->{
            if(found.isEmpty()){results.setText("معنی پیدا نشد. املای کلمه را بررسی کن.\nNo entry found.");return;}
            StringBuilder out=new StringBuilder();for(String item:found){String[] p=item.split("\\n",2);out.append("• ").append(p[0]).append("\n").append(p.length>1?p[1]:"").append("\n\n");}results.setText(out.toString().trim());
        });},"RaniDictionarySearch").start();
    }
    private void refreshStatus() {
        boolean ready=DictionaryManager.isDownloaded(this);long bytes=DictionaryManager.downloadedBytes(this);
        status.setText(ready?"دیکشنری آماده و آفلاین است.":(bytes>0?"دانلود نیمه‌کاره: "+mb(bytes)+" MB؛ می‌توانی ادامه بدهی.":"هنوز دانلود نشده است."));
        downloadButton.setText(ready?"دیکشنری نصب شده است":(bytes>0?"ادامه دانلود دیکشنری":"دانلود دیکشنری • حدود ۱۸ مگابایت"));
        progress.setProgress(ready?100:(int)Math.min(99,bytes*100L/17899907L));pauseButton.setEnabled(!ready&&bytes>0);
    }
    @Override protected void onDestroy(){ if(tts!=null){tts.stop();tts.shutdown();tts=null;} super.onDestroy(); }
    private String mb(long n){return String.format(Locale.US,"%.1f",n/1048576.0);}
    private int dp(float v){return (int)(v*getResources().getDisplayMetrics().density+0.5f);}
    private LinearLayout.LayoutParams params(int w,int h,int l,int t,int r,int b){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(w,h);p.setMargins(dp(l),dp(t),dp(r),dp(b));return p;}
    private LinearLayout panel(){LinearLayout v=new LinearLayout(this);v.setPadding(dp(13),dp(12),dp(13),dp(12));v.setOrientation(LinearLayout.VERTICAL);v.setBackground(round(PANEL,15));return v;}
    private GradientDrawable round(int c,int r){GradientDrawable d=new GradientDrawable();d.setColor(c);d.setCornerRadius(dp(r));return d;}
    private TextView text(String s,int z,int c,boolean b){TextView t=new TextView(this);t.setText(s);t.setTextSize(z);t.setTextColor(c);if(b)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return t;}
    private Button button(String s,int bg,int fg){Button b=new Button(this);b.setText(s);b.setTextSize(13);b.setTextColor(fg);b.setAllCaps(false);b.setBackground(round(bg,12));return b;}
}
