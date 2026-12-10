package com.tokizol.cut;
import android.app.Activity;
import android.os.*;
import android.content.*;
import android.graphics.*;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.provider.MediaStore;
import android.view.*;
import android.widget.*;
import androidx.media3.common.*;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.effect.Presentation;
import androidx.media3.transformer.*;
import com.yausername.youtubedl_android.YoutubeDL;
import com.yausername.youtubedl_android.YoutubeDLRequest;
import com.yausername.ffmpeg.FFmpeg;
import kotlin.Unit;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
@UnstableApi
public class MainActivity extends Activity {
 private final ExecutorService worker=Executors.newSingleThreadExecutor();
 private EditText link; private TextView status, selected; private Spinner count,length,resolution,framing;
 private CheckBox permission, downloadOnly; private Button start,pick,cancel;
 private ProgressBar bar; private Uri input; private volatile boolean stopped; private boolean busy;
 private Transformer transformer; private File job; private volatile boolean downloading;
 private String processId; private int done; private int requested; private boolean crop; private int height;
 private final String folder="Movies/TokizolCut";
 private int dp(int x){return (int)(getResources().getDisplayMetrics().density*x+.5f);}
 private void label(LinearLayout l,String s){TextView t=new TextView(this);t.setText(s);t.setTextSize(14);t.setPadding(0,dp(12),0,dp(4));l.addView(t);}
 private Spinner spinner(LinearLayout l,String[] a,int index){Spinner s=new Spinner(this);ArrayAdapter<String> ad=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,a);ad.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);s.setAdapter(ad);s.setSelection(index);l.addView(s);return s;}
 private Button button(LinearLayout l,String title){Button b=new Button(this);b.setText(title);l.addView(b);return b;}
 @Override public void onCreate(Bundle b){super.onCreate(b);
 getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
 ScrollView scroll=new ScrollView(this);LinearLayout l=new LinearLayout(this);l.setOrientation(1);l.setPadding(dp(20),dp(20),dp(20),dp(24));scroll.addView(l);setContentView(scroll);
 TextView title=new TextView(this);title.setText("TOKIZOL CUT");title.setTextSize(30);title.setTypeface(null,Typeface.BOLD);l.addView(title);
 label(l,"0.1 ALPHA · локальная обработка · без подписок");
 label(l,"Ссылка на разрешённое к скачиванию видео");link=new EditText(this);link.setSingleLine(true);link.setInputType(17);link.setHint("https://…");l.addView(link);
 pick=button(l,"Выбрать видео с телефона");selected=new TextView(this);selected.setText("Файл не выбран");l.addView(selected);
 label(l,"Количество клипов (до)");count=spinner(l,new String[]{"3","6","10","20"},1);
 label(l,"Длительность");length=spinner(l,new String[]{"30 сек.","60 сек.","90 сек."},1);
 label(l,"Экспорт MP4");resolution=spinner(l,new String[]{"720 × 1280","1080 × 1920"},1);
 label(l,"Кадрирование 9:16");framing=spinner(l,new String[]{"Целиком, с полями","Заполнить экран (центр)"},0);
 downloadOnly=new CheckBox(this);downloadOnly.setText("Только сохранить исходник (по ссылке)");l.addView(downloadOnly);
 permission=new CheckBox(this);permission.setText("У меня есть разрешение на скачивание и использование материала");l.addView(permission);
 start=button(l,"Начать обработку");cancel=button(l,"Отмена");cancel.setEnabled(false);
 bar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);bar.setMax(100);l.addView(bar);
 status=new TextView(this);status.setText("Выход: Movies/TokizolCut. Выбор сцен по визуальной активности; без понимания сюжета.");l.addView(status);
 pick.setOnClickListener(v->{Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("video/*");i.addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,1);});
 start.setOnClickListener(v->begin());cancel.setOnClickListener(v->stop());
 }
 @Override protected void onActivityResult(int r,int c,Intent d){super.onActivityResult(r,c,d);if(r==1&&c==RESULT_OK&&d!=null){input=d.getData();link.setText("");selected.setText("Видео выбрано");}}
 private void report(String s,int p){runOnUiThread(()->{status.setText(s);bar.setProgress(Math.max(0,Math.min(100,p)));});}
 private void controls(boolean active){busy=active;start.setEnabled(!active);pick.setEnabled(!active);cancel.setEnabled(active);link.setEnabled(!active);count.setEnabled(!active);length.setEnabled(!active);resolution.setEnabled(!active);framing.setEnabled(!active);permission.setEnabled(!active);downloadOnly.setEnabled(!active);}
 private void begin(){if(busy)return;
 String url=link.getText().toString().trim();Uri local=input;
 if(url.isEmpty()&&local==null){status.setText("Выбери видео или вставь ссылку");return;}
 if(!url.isEmpty()&&(!url.startsWith("https://")||!permission.isChecked())){status.setText("Нужна HTTPS-ссылка и разрешение на скачивание");return;}
 boolean only=downloadOnly.isChecked();if(only&&url.isEmpty()){status.setText("Режим скачивания предназначен для ссылок");return;}
 requested=Integer.parseInt(count.getSelectedItem().toString());long clipLength=new long[]{30000,60000,90000}[length.getSelectedItemPosition()];height=resolution.getSelectedItemPosition()==0?1280:1920;crop=framing.getSelectedItemPosition()==1;
 stopped=false;done=0;controls(true);job=new File(getFilesDir(),"job_"+System.currentTimeMillis());if(!job.mkdirs()){finishJob("Не удалось создать временную папку");return;}processId=job.getName();
 worker.execute(()->{try{
 Uri source=url.isEmpty()?local:download(url);
 if(stopped)throw new InterruptedException();
 if(only){File f=new File(source.getPath());save(f,"source_"+job.getName()+".mp4");finishJob("Исходник сохранён в Movies/TokizolCut");return;}
 List<ClipRanker.Clip> clips=analyze(source,clipLength,requested);
 if(stopped)throw new InterruptedException();
 if(clips.isEmpty())throw new IOException("Не удалось найти пригодные фрагменты");
 runOnUiThread(()->export(source,clips,0));
 }catch(Exception e){finishJob(stopped?"Отменено":("Ошибка: "+e.getMessage()));}});
 }
 private Uri download(String url)throws Exception{
 report("Подготовка скачивания…",0);YoutubeDL.getInstance().init(getApplicationContext());FFmpeg.getInstance().init(getApplicationContext());
 YoutubeDLRequest req=new YoutubeDLRequest(url);req.addOption("--no-playlist");req.addOption("--no-mtime");req.addOption("-f","bestvideo[height<=1080][ext=mp4]+bestaudio[ext=m4a]/best[height<=1080][ext=mp4]");req.addOption("--merge-output-format","mp4");req.addOption("-o",new File(job,"source.%(ext)s").getAbsolutePath());
 if(stopped)throw new InterruptedException();downloading=true;
 try{YoutubeDL.getInstance().execute(req,processId,(p,eta,line)->{if(p>=0)report("Скачивание: "+Math.round(p)+"%",(int)(p*.25));return Unit.INSTANCE;});}finally{downloading=false;}
 File f=new File(job,"source.mp4");if(!f.isFile()||f.length()==0)throw new IOException("MP4 не получен. Попробуй импортировать исходный файл.");return Uri.fromFile(f);
 }
 private List<ClipRanker.Clip> analyze(Uri src,long clipLength,int max)throws Exception{
 report("Анализ кадров…",26);MediaMetadataRetriever r=new MediaMetadataRetriever();
 try{r.setDataSource(this,src);long total=Long.parseLong(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION));if(total<1000)throw new IOException("Видео слишком короткое");
 long step=Math.max(2000,(total+1799)/1800);int n=(int)((total+step-1)/step);double[] motion=new double[n],light=new double[n];int[] last=null;int decoded=0;
 for(int i=0;i<n;i++){if(stopped)throw new InterruptedException();Bitmap bmp=r.getScaledFrameAtTime(Math.min(total-1,i*step)*1000,MediaMetadataRetriever.OPTION_CLOSEST,64,36);if(bmp!=null){int[] pixels=new int[bmp.getWidth()*bmp.getHeight()];bmp.getPixels(pixels,0,bmp.getWidth(),0,0,bmp.getWidth(),bmp.getHeight());bmp.recycle();double diff=0,lum=0;for(int j=0;j<pixels.length;j++){int a=pixels[j];lum+=(Color.red(a)*.2126+Color.green(a)*.7152+Color.blue(a)*.0722)/255.;if(last!=null&&last.length==pixels.length){int old=last[j];diff+=(Math.abs(Color.red(a)-Color.red(old))+Math.abs(Color.green(a)-Color.green(old))+Math.abs(Color.blue(a)-Color.blue(old)))/765.;}}light[i]=lum/pixels.length;motion[i]=diff/pixels.length;last=pixels;decoded++;}else{light[i]=0;motion[i]=0;}if(i%10==0)report("Анализ кадров: "+(i+1)+" / "+n,26+24*i/n);}
 if(decoded==0)throw new IOException("Кодек не поддерживается");return ClipRanker.rank(motion,light,step,total,max,clipLength);
 }finally{r.release();}
 }
 private void export(Uri src,List<ClipRanker.Clip> clips,int index){
 if(stopped){finishJob("Отменено. Сохранено: "+done);return;}if(index>=clips.size()){finishJob("Готово: "+done+" из "+requested+". Файлы: Movies/TokizolCut");return;}
 ClipRanker.Clip c=clips.get(index);File out=new File(job,"clip_"+index+".mp4");
 report("Монтаж "+(index+1)+" / "+clips.size()+" · "+c.start()/1000+"–"+c.end()/1000+" сек.",50+49*index/clips.size());
 try{
 MediaItem item=new MediaItem.Builder().setUri(src).setClippingConfiguration(new MediaItem.ClippingConfiguration.Builder().setStartPositionMs(c.start()).setEndPositionMs(c.end()).build()).build();
 List<Effect> effects=Arrays.asList(Presentation.createForAspectRatio(9f/16f,crop?Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP:Presentation.LAYOUT_SCALE_TO_FIT),Presentation.createForHeight(height));
 EditedMediaItem edit=new EditedMediaItem.Builder(item).setEffects(new Effects(Collections.emptyList(),effects)).build();
 transformer=new Transformer.Builder(this).setVideoMimeType(MimeTypes.VIDEO_H264).setAudioMimeType(MimeTypes.AUDIO_AAC).addListener(new Transformer.Listener(){
 @Override public void onCompleted(Composition composition,ExportResult result){transformer=null;worker.execute(()->{try{if(stopped){finishJob("Отменено. Сохранено: "+done);return;}save(out,job.getName()+"_"+String.format(Locale.ROOT,"%02d",index+1)+".mp4");done++;out.delete();runOnUiThread(()->export(src,clips,index+1));}catch(Exception e){finishJob("Ошибка сохранения: "+e.getMessage());}});}
 @Override public void onError(Composition composition,ExportResult result,ExportException error){transformer=null;finishJob("Ошибка экспорта: "+error.getMessage()+". Сохранено: "+done);}
 }).build();transformer.start(edit,out.getAbsolutePath());
 }catch(Exception e){finishJob("Ошибка запуска экспорта: "+e.getMessage());}
 }
 private void save(File f,String name)throws IOException{ContentValues values=new ContentValues();values.put(MediaStore.Video.Media.DISPLAY_NAME,name);values.put(MediaStore.Video.Media.MIME_TYPE,"video/mp4");values.put(MediaStore.Video.Media.RELATIVE_PATH,folder);values.put(MediaStore.Video.Media.IS_PENDING,1);Uri uri=getContentResolver().insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI,values);if(uri==null)throw new IOException("Нет доступа к папке");try(InputStream in=new FileInputStream(f);OutputStream out=getContentResolver().openOutputStream(uri)){if(out==null)throw new IOException("Нет доступа к файлу");byte[] buffer=new byte[1024*1024];for(int n;(n=in.read(buffer))!=-1;)out.write(buffer,0,n);}catch(Exception e){getContentResolver().delete(uri,null,null);throw new IOException(e);}values.clear();values.put(MediaStore.Video.Media.IS_PENDING,0);getContentResolver().update(uri,values,null,null);}
 private void stop(){stopped=true;status.setText("Остановка…");if(downloading){new Thread(()->{try{YoutubeDL.getInstance().destroyProcessById(processId);}catch(Exception ignored){}}).start();}if(transformer!=null){transformer.cancel();transformer=null;finishJob("Отменено. Сохранено: "+done);}}
 private void finishJob(String message){runOnUiThread(()->{if(!busy)return;File temp=job;job=null;controls(false);bar.setProgress(message.startsWith("Готово")||message.startsWith("Исходник")?100:0);status.setText(message);if(temp!=null)worker.execute(()->deleteTree(temp));});}
 private static void deleteTree(File f){File[] files=f.listFiles();if(files!=null)for(File c:files)deleteTree(c);f.delete();}
 @Override protected void onDestroy(){if(busy)stop();super.onDestroy();}
}