package star;
import java.util.*;

/** Original, locally generated 64px outfits. Imported records never fetch remote images. */
final class MonsterStyle {
    static String form(String name){
        String n=name.toLowerCase(Locale.ROOT);
        if(any(n,"werewolf","狼人","wolfkin","wererat","鼠人"))return "hunter";
        if(any(n,"wolf","狼","hound","獵犬","dog","mastiff"))return "wolf";
        if(any(n,"spider","蜘蛛","蛛"))return "spider";
        if(any(n,"skeleton","骷髏"))return "skeleton";
        if(any(n,"bear","熊")&&!any(n,"bugbear","熊地精","owlbear","梟熊"))return "bear";
        if(any(n,"zombie","殭屍","喪屍"))return "zombie";
        if(any(n,"horse","pony","戰馬","馱馬","野馬"))return "horse";
        if(any(n,"rabbit","hare","兔"))return "rabbit";
        if(any(n,"fox","狐狸"))return "fox";
        if(any(n,"boar","野豬","pig"))return "pig";
        if(any(n,"goat","山羊"))return "goat";
        if(any(n,"bat swarm","giant bat","蝙蝠")||n.equals("bat"))return "bat";
        if(any(n,"goblin","orc","troll","ogre","哥布林","地精","獸人","巨魔","食人魔"))return "raider";
        if(any(n,"drow","dark elf","卓爾","黑暗精靈"))return "night";
        if(any(n,"lich","wight","ghoul","vampire","幽魂","食屍鬼","巫妖","吸血鬼"))return "undead";
        if(any(n,"mage","wizard","priest","witch","術士","法師","祭司","牧師"))return "mage";
        if(any(n,"dragon","kobold","lizard","龍","蜥蜴","狗頭人"))return "scale";
        if(any(n,"devil","demon","fiend","惡魔","魔鬼","煉獄"))return "ember";
        if(any(n,"bandit","scout","assassin","ranger","強盜","斥候","刺客"))return "hunter";
        return "guard";
    }
    static boolean any(String s,String... tags){for(String tag:tags)if(s.contains(tag))return true;return false;}
    static boolean outfit(String key){return switch(key){
        case "raider","night","undead","mage","scale","ember","hunter","guard" -> true;
        default -> false;
    };}
    static void fill(byte[] raw,int x,int y,int w,int h,int color){
        for(int j=y;j<y+h;j++)for(int i=x;i<x+w;i++){
            int k=(j*64+i)*4;
            raw[k]=(byte)(color>>16);raw[k+1]=(byte)(color>>8);raw[k+2]=(byte)color;raw[k+3]=(byte)255;
        }
    }
    static int dark(int rgb){return (rgb&0xfefefe)>>1;}
    static byte[] paint(String key){
        // skin, hood, tunic, metal, eyes
        int[] c=switch(key){
            case "raider"->new int[]{0x8fa456,0x402d26,0x77432c,0xdaa968,0xf8cc58};
            case "night"->new int[]{0x725e89,0xd5cce1,0x372746,0xb69ce4,0xf0527d};
            case "undead"->new int[]{0x95ac9d,0x262435,0x433146,0x97bfba,0x71fff2};
            case "mage"->new int[]{0xce976c,0x39326e,0x594582,0xe0bb69,0x81e8fc};
            case "scale"->new int[]{0x448d84,0x1e4844,0x245053,0xf2b961,0xffc34b};
            case "ember"->new int[]{0xb54437,0x341f2a,0x59263b,0xf59146,0xffec80};
            case "hunter"->new int[]{0xb8825e,0x293f34,0x496749,0xc1955e,0x73aa8b};
            default->new int[]{0xc09270,0x424e63,0x395a79,0xddb762,0x6cc7de};
        };
        byte[] r=new byte[16384];int face=c[0],hood=c[1],coat=c[2],trim=c[3],eye=c[4],ink=0x201c26;
        fill(r,0,0,32,16,hood);fill(r,8,9,8,7,face);
        fill(r,9,11,6,2,dark(face));fill(r,9,11,2,1,ink);fill(r,13,11,2,1,ink);
        fill(r,10,12,1,1,eye);fill(r,13,12,1,1,eye);fill(r,11,14,2,1,ink);
        fill(r,32,8,8,8,dark(hood));fill(r,48,8,16,8,dark(hood));fill(r,40,0,8,8,hood);
        fill(r,40,8,8,2,hood);fill(r,40,10,1,5,hood);fill(r,47,10,1,5,hood);
        fill(r,41,9,6,1,trim);fill(r,43,8,2,2,trim);fill(r,43,9,1,1,eye);
        if(key.equals("raider")||key.equals("ember")||key.equals("scale")){
            fill(r,41,13,1,2,0xffe9cd);fill(r,46,13,1,2,0xffe9cd);
        }
        if(key.equals("hunter")||key.equals("guard"))fill(r,41,13,6,3,dark(hood));
        fill(r,16,16,24,16,coat);fill(r,20,20,8,1,trim);fill(r,21,21,6,1,hood);
        fill(r,23,22,2,6,dark(coat));fill(r,23,22,2,2,trim);fill(r,23,22,1,1,eye);
        fill(r,16,28,24,2,ink);fill(r,23,28,2,2,trim);fill(r,32,21,8,8,dark(coat));
        fill(r,35,22,2,5,trim);fill(r,34,23,4,1,trim);
        for(int i=0;i<2;i++){
            int x=i==0?40:32,y=i==0?16:48;
            fill(r,x,y,16,16,coat);fill(r,x,y+4,16,2,hood);fill(r,x,y+6,16,1,trim);
            fill(r,x,y+10,16,4,dark(hood));fill(r,x,y+13,16,1,trim);fill(r,x,y+14,16,2,face);
            x=i==0?0:16;fill(r,x,y,16,16,dark(coat));fill(r,x,y+9,16,1,trim);
            fill(r,x,y+10,16,6,ink);fill(r,x+4,y+11,4,1,hood);
        }
        return r;
    }
}
