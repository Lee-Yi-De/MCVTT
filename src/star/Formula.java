package star;

import java.util.*;
import java.util.random.RandomGenerator;
import static star.Table.*;

/** Parse and check the entire expression before any random draw. */
final class Formula {
    static final int MAX_LENGTH=128, MAX_DICE=40, LIMIT=1_000_000;
    final String text;
    final boolean critical;
    private int at, dice;
    private Formula(String raw,boolean crit){
        check(raw!=null&&raw.length()<=MAX_LENGTH,"公式最多 128 字");
        StringBuilder out=new StringBuilder();
        for(char c:raw.toCharArray()){
            if(c>=0xff01&&c<=0xff5e)c-=0xfee0;
            out.append(switch(c){
                case 'D','K','H','L' -> Character.toLowerCase(c);
                case '×' -> '*';case '÷' -> '/';case '−' -> '-';case '　' -> ' ';
                default -> c;
            });
        }
        text=out.toString().strip();critical=crit;
    }
    interface Eval {int run(RandomGenerator rng,StringJoiner details);}
    record Node(int min,int max,Eval eval){}
    record Plan(String text,Node root,int count,boolean critical){
        Roll run(RandomGenerator rng){
            StringJoiner details=new StringJoiner("  ");
            int result=root.eval.run(rng,details);
            return new Roll(result,text+(critical&&count!=0?" 暴擊":"")+
                (details.length()==0?"":"  "+details)+" = "+result);
        }
    }
    static Plan parse(String raw,boolean crit){
        Formula f=new Formula(raw,crit);
        check(!f.text.isEmpty(),"請輸入公式，例如 d20+5+d4");
        Node root=f.sum(0);
        if(f.peek()!=0||f.at!=f.text.length())throw f.error("請檢查運算符號或右括號");
        return new Plan(f.text,root,f.dice,crit);
    }
    static String action(String raw,boolean attack){
        Plan p=parse(raw,false);
        if(attack)parse(raw,true);
        return p.text();
    }
    IllegalArgumentException error(String cause){return new IllegalArgumentException("第 "+(at+1)+" 字 · "+cause);}
    private char peek(){
        while(at<text.length()&&text.charAt(at)==' ')at++;
        return at==text.length()?0:text.charAt(at);
    }
    private boolean take(char c){if(peek()!=c)return false;at++;return true;}
    private static boolean digit(char c){return c>='0'&&c<='9';}
    private int integer(){
        if(!digit(peek()))throw error("請填整數");
        int n=0;
        while(at<text.length()&&digit(text.charAt(at))){
            n=n*10+(text.charAt(at++)-'0');check(n<=LIMIT,"整數不可超過 1000000");
        }
        return n;
    }
    private Node sum(int depth){
        Node x=product(depth);
        while(peek()=='+'||peek()=='-'){char op=text.charAt(at++);x=combine(x,op,product(depth));}
        return x;
    }
    private Node product(int depth){
        Node x=term(depth);
        while(peek()=='*'||peek()=='/'){char op=text.charAt(at++);x=combine(x,op,term(depth));}
        return x;
    }
    private Node term(int depth){
        boolean negative=take('-');if(!negative)take('+');
        Node n;
        if(take('(')){
            check(depth<8,"括號最多 8 層");n=sum(depth+1);
            if(!take(')'))throw error("缺少右括號");
        }else{
            boolean omitted=peek()=='d';
            if(!omitted&&!digit(peek()))throw error("請填骰子、整數或括號");
            int num=omitted?1:integer();
            n=take('d')?pool(num):new Node(num,num,(r,s)->num);
        }
        return negative?new Node(-n.max,-n.min,(r,s)->-n.eval.run(r,s)):n;
    }
    private Node pool(int num){
        int sides=integer();
        check(num>0&&num<=MAX_DICE-dice,"整條公式共可擲 1–40 顆骰子");
        check(sides>=2&&sides<=100,"每顆骰子須為 2–100 面");
        dice+=num;
        boolean pick=take('k'),high=pick&&take('h');
        if(pick&&!high&&!take('l'))throw error("取高用 kh1，取低用 kl1");
        int keep=pick?(digit(peek())?integer():1):num;
        check(keep>=1&&keep<=num,"保留顆數須在 1 到 "+num+" 之間");
        int times=critical?2:1;
        return new Node(keep*times,keep*sides*times,(rng,parts)->{
            int sum=0;
            for(int round=0;round<times;round++){
                int[] values=new int[num];
                StringJoiner rolls=new StringJoiner(",","[","]");
                for(int j=0;j<num;j++){values[j]=1+rng.nextInt(sides);rolls.add(""+values[j]);}
                if(pick)Arrays.sort(values);
                int value=0;
                for(int j=0;j<keep;j++)value+=values[high?num-1-j:j];
                parts.add(num+"d"+sides+rolls+(pick?(high?"取高":"取低")+keep+"→"+value:""));
                sum+=value;
            }
            return sum;
        });
    }
    private static long calc(long x,char op,long y){
        return switch(op){case '+'->x+y;case '-'->x-y;case '*'->x*y;case '/'->Math.floorDiv(x,y);default->throw new AssertionError();};
    }
    // Endpoints bound every result, including negatives, for a divisor of fixed sign.
    private Node combine(Node a,char op,Node b){
        check(op!='/'||b.min>0||b.max<0,"除數不能為零或有可能為零");
        long lo=Long.MAX_VALUE,hi=Long.MIN_VALUE;
        for(int x:new int[]{a.min,a.max})for(int y:new int[]{b.min,b.max}){
            long n=calc(x,op,y);lo=Math.min(lo,n);hi=Math.max(hi,n);
        }
        check(lo>=-LIMIT&&hi<=LIMIT,"中間值或總和超過 ±1000000");
        return new Node((int)lo,(int)hi,(r,s)->(int)calc(a.eval.run(r,s),op,b.eval.run(r,s)));
    }
}
