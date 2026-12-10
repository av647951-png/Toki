package com.tokizol.cut;
import java.util.*;
public final class ClipRanker {
 public record Clip(long start,long end,double score) {}
 public static List<Clip> rank(double[] motion,double[] brightness,long step,long duration,int wanted,long length) {
 if(step<=0||duration<=0||wanted<=0||length<=0||motion.length!=brightness.length||motion.length==0) throw new IllegalArgumentException();
 long span=Math.min(length,duration);
 List<Clip> candidates=new ArrayList<>();
 long stride=Math.max(step,5000);
 for(long start=0;;start+=stride){
 start=Math.min(start,duration-span);
 int a=(int)Math.min(motion.length-1,start/step), b=(int)Math.min(motion.length,Math.max(a+1,(start+span+step-1)/step));
 double sum=0, hook=0; int dark=0, cuts=0;
 for(int i=a;i<b;i++){
 double m=Math.max(0,Math.min(1,motion[i]));
 double value=Math.min(m,.38)+.12*Math.min(1,m/.22);
 sum+=value; if(i<a+Math.max(1,5000/step)) hook=Math.max(hook,value);
 if(brightness[i]<.055)dark++; if(m>.19)cuts++;
 }
 int n=b-a;
 double score=sum/n+.30*hook+.10*Math.min(1,cuts/Math.max(1.,n*.30))-.35*dark/n;
 candidates.add(new Clip(start,start+span,score));
 if(start==duration-span)break;
 }
 candidates.sort(Comparator.comparingDouble(Clip::score).reversed().thenComparingLong(Clip::start));
 List<Clip> chosen=new ArrayList<>();
 for(Clip c:candidates){boolean overlap=false;for(Clip old:chosen)if(c.start()<old.end()&&c.end()>old.start()){overlap=true;break;}if(!overlap)chosen.add(c);if(chosen.size()==wanted)break;}
 return chosen;
 }
}