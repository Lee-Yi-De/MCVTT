package star;
import java.util.*;
import static star.Table.*;

/** Players receive only the published text of a handout. */
final class Journal {
    record Page(String id,String title,String body,String secret,boolean shared){
        Page publicCopy(){return new Page(id,title,body,"",true);}
    }
    List<Page> pages=new ArrayList<>();
    List<Page> visible(boolean gm){return gm?List.copyOf(pages):pages.stream().filter(Page::shared).map(Page::publicCopy).toList();}
    void edit(String op,String key,String text){
        Page p=pages.stream().filter(it->it.id.equals(key)).findFirst().orElse(null);
        if(op.equals("newPage")){
            check(pages.size()<40,"筆記已滿");pages.add(new Page(id(),clean(text,38),"","",false));return;
        }
        check(p!=null,"先選一則筆記");
        String next=text.isEmpty()?"":clean(text,800);
        Page copy=switch(op){
            case "pageTitle" -> new Page(key,clean(text,38),p.body,p.secret,p.shared);
            case "pageBody" -> new Page(key,p.title,next,p.secret,p.shared);
            case "pageSecret" -> new Page(key,p.title,p.body,next,p.shared);
            case "publish" -> new Page(key,p.title,p.body,p.secret,!p.shared);
            case "dropPage" -> null;
            default -> throw new IllegalArgumentException("未知筆記操作");
        };
        if(copy==null)pages.remove(p);else pages.set(pages.indexOf(p),copy);
    }
}
