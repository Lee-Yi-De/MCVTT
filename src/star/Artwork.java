package star;
import java.io.*;
import java.util.*;
import java.nio.file.*;
import java.security.*;
import static star.Table.*;

/** Only fixed-size raw RGBA crosses the network. No client path or image decoder on server. */
final class Artwork {
    static final int W=240,H=320,LEN=W*H*4,CHUNK=25600,COUNT=16;
    static String digest(byte[] bytes){
        try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));}
        catch(NoSuchAlgorithmException impossible){throw new AssertionError(impossible);}
    }
    static boolean valid(String id){return id!=null&&id.matches("[0-9a-f]{64}");}
    static final class Upload{
        String actor,prior;int next,side;long began;
        StringBuilder data=new StringBuilder();
        byte[] append(String id,int index,int layout,String chunk,String old){
            if(index==0){actor=id;side=layout;prior=old;next=0;began=System.nanoTime();data.setLength(0);}
            check(index>=0&&index<COUNT&&actor!=null&&actor.equals(id)&&Objects.equals(old,prior)&&index==next&&layout==side&&side>=0&&side<3&&System.nanoTime()-began<30000000000L,"立繪上傳已中斷，請重試");
            check(chunk.length()==CHUNK,"立繪分段長度錯誤");
            data.append(chunk);next++;
            if(next!=COUNT)return null;
            byte[] raw=Base64.getDecoder().decode(data.toString());
            check(raw.length==LEN,"立繪尺寸錯誤");return raw;
        }
    }
    static String save(Path folder,byte[] bytes)throws IOException{
        check(bytes.length==LEN,"立繪格式錯誤");String id=digest(bytes);
        Path dir=Files.createDirectories(folder.resolve("portraits")),file=dir.resolve(id+".rgba");
        if(!Files.isRegularFile(file)){
            try(var it=Files.list(dir)){check(it.limit(256).count()<256,"已達 256 張立繪，請洽主持人");}
            Path tmp=Files.createTempFile(dir,"new",".tmp");
            try{Files.write(tmp,bytes);Files.move(tmp,file,StandardCopyOption.REPLACE_EXISTING);}
            finally{Files.deleteIfExists(tmp);}
        }
        return id;
    }
    static byte[] read(Path folder,String id)throws IOException{
        check(valid(id),"找不到立繪");Path p=folder.resolve("portraits").resolve(id+".rgba");
        check(Files.size(p)==LEN,"立繪資料不完整");byte[] raw=Files.readAllBytes(p);
        check(id.equals(digest(raw)),"立繪校驗失敗");return raw;
    }
    static final int N=16;
    static String encode(int[] pixels){
        check(pixels.length==N*N,"畫布尺寸錯誤");
        var b=java.nio.ByteBuffer.allocate(N*N*4);for(int c:pixels)b.putInt(c);
        return Base64.getEncoder().encodeToString(b.array());
    }
    static int[] decode(String data){
        check(data.length()==1368,"圖案長度錯誤");
        var b=java.nio.ByteBuffer.wrap(Base64.getDecoder().decode(data));check(b.remaining()==N*N*4,"圖案格式錯誤");
        int[] px=new int[N*N];for(int i=0;i<px.length;i++){
            int c=b.getInt();check(c==0||(c>>>24)==255,"不支援半透明像素");px[i]=c;
        }
        return px;
    }
    static void fill(int[] px,int cell,int color){
        int old=px[cell];if(old==color)return;
        var q=new ArrayDeque<Integer>();q.add(cell);
        while(!q.isEmpty()){
            int i=q.removeFirst();if(px[i]!=old)continue;
            px[i]=color;
            if(i%N>0)q.add(i-1);if(i%N<N-1)q.add(i+1);
            if(i>=N)q.add(i-N);if(i<px.length-N)q.add(i+N);
        }
    }
}
