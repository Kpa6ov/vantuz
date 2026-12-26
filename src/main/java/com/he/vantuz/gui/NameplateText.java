package com.he.vantuz.gui;

import net.minecraft.text.MutableText;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Style;
import net.minecraft.text.StyleSpriteSource;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Logical (not bidi-reordered) UTF-16 ranges that retain the inherited native style. */
final class NameplateText {
    private NameplateText() {}
    private record Span(int end, Style style) {}
    static final class Rich {
        static final Rich EMPTY = new Rich("", List.of());
        final String plain;
        final List<Span> spans;
        Rich(String plain, List<Span> spans) { this.plain = plain; this.spans = spans; }
        boolean empty() { return plain.isEmpty(); }
        boolean substantive() {
            for (int i=0;i<plain.length();) {
                int cp=plain.codePointAt(i);
                if (!Character.isWhitespace(cp) || !styleAt(i).getFont().equals(StyleSpriteSource.DEFAULT)) return true;
                i+=Character.charCount(cp);
            }
            return false;
        }
        Style styleAt(int i) {
            for (Span s : spans) if (i<s.end) return s.style;
            return Style.EMPTY;
        }
        Rich slice(int a,int b) {
            if (a==0 && b==plain.length()) return this;
            if (a>=b) return EMPTY;
            var runs=new ArrayList<Span>();
            int from=0;
            for (Span span:spans) {
                if (span.end>a) runs.add(new Span(Math.min(span.end,b)-a,span.style));
                from=span.end;
                if (from>=b) break;
            }
            return new Rich(plain.substring(a,b),List.copyOf(runs));
        }
        Rich plus(Rich other) {
            if (empty()) return other;
            if (other.empty()) return this;
            var s=new ArrayList<Span>(spans);
            for (Span i:other.spans) add(s,plain.length()+i.end,i.style);
            return new Rich(plain+other.plain,List.copyOf(s));
        }
        // Both components denote the same nickname. Explicit TAB attributes override
        // inherited team attributes; a plain TAB does not erase the scoreboard color.
        Rich over(Rich base) {
            if (base.empty() || !plain.equalsIgnoreCase(base.plain) || plain.length()!=base.plain.length()) return this;
            var s=new ArrayList<Span>();
            int i=0,j=0;
            while (i<spans.size() && j<base.spans.size()) {
                Span top=spans.get(i), parent=base.spans.get(j);
                int end=Math.min(top.end,parent.end);
                add(s,end,top.style.withParent(parent.style));
                if (end==top.end) i++;
                if (end==parent.end) j++;
            }
            return new Rich(plain,List.copyOf(s));
        }
        MutableText text() {
            var out=Text.empty();
            int start=0;
            for (Span span:spans) {
                out.append(Text.literal(plain.substring(start,span.end)).setStyle(span.style));
                start=span.end;
            }
            return out;
        }
        OrderedText ordered() { return text().asOrderedText(); }
        boolean styled() { return spans.stream().anyMatch(s->!s.style.isEmpty()); }
    }
    private static void add(List<Span> spans,int end,Style style) {
        int n=spans.size();
        if(n>0 && spans.get(n-1).style.equals(style)) spans.set(n-1,new Span(end,style));
        else spans.add(new Span(end,style));
    }
    static Rich literal(String value) {
        return value==null || value.isEmpty()?Rich.EMPTY:read(Text.literal(value),Style.EMPTY);
    }
    private static final int MAX_CHARS=512, MAX_SOURCE=4096, MAX_PARTS=128;
    static Rich read(Text value,Style parent) {
        if(value==null) return Rich.EMPTY;
        var str=new StringBuilder(); var spans=new ArrayList<Span>();
        int[] remaining={MAX_SOURCE,MAX_PARTS};
        value.visit((style,raw)->{
            if(--remaining[1]<0) return Optional.of(Boolean.TRUE);
            // These glyphs have no click target. Do not copy entity-bound hover/click data.
            Style base=style.withClickEvent(null).withHoverEvent(null).withInsertion(null);
            Style active=base; int point=str.length();
            for (int i=0;i<raw.length();) {
                if(remaining[0]<=0 || str.length()>=MAX_CHARS){if(str.length()>point)add(spans,str.length(),active);return Optional.of(Boolean.TRUE);}
                int cp=raw.codePointAt(i),size=Character.charCount(cp); remaining[0]-=size;
                if(cp==0xa7 && i+1==raw.length())break;
                if(cp==0xa7 && i+1<raw.length()) {
                    if(str.length()>point){add(spans,str.length(),active);point=str.length();}
                    char code=raw.charAt(i+1);
                    if((code=='x'||code=='X') && i+14<=raw.length()) {
                        int rgb=0;boolean valid=true;
                        for(int k=0;k<6;k++){int pos=i+2+2*k,digit=Character.digit(raw.charAt(pos+1),16);if(raw.charAt(pos)!=0xa7||digit<0){valid=false;break;}rgb=(rgb<<4)|digit;}
                        if(valid){active=active.withExclusiveFormatting(Formatting.WHITE).withColor(rgb);i+=14;remaining[0]-=13;continue;}
                    }
                    Formatting f=Formatting.byCode(code);
                    if(f!=null) active=f==Formatting.RESET?base:active.withExclusiveFormatting(f);
                    i+=2;remaining[0]--;continue;
                }
                if(str.length()+size>MAX_CHARS){if(str.length()>point)add(spans,str.length(),active);return Optional.of(Boolean.TRUE);}
                if(cp>=0xd800 && cp<=0xdfff) cp=0xfffd;
                if(Character.isISOControl(cp)) cp=' ';
                str.appendCodePoint(cp);i+=size;
            }
            if(str.length()>point && (spans.isEmpty() || spans.get(spans.size()-1).end<str.length())) add(spans,str.length(),active);
            return Optional.empty();
        },parent);
        return str.isEmpty()?Rich.EMPTY:new Rich(str.toString(),List.copyOf(spans));
    }
    record Parts(Rich before,Rich name,Rich after) {}
    private static boolean word(int c){return Character.isLetterOrDigit(c)||c=='_';}
    static Parts split(Rich rich,String name) {
        if(rich.empty() || name==null || name.isEmpty())return null;
        String s=rich.plain;int found=-1;
        for(int i=0; i+name.length()<=s.length();) {
            int end=i+name.length();
            if(s.regionMatches(true,i,name,0,name.length())
                    && (i==0 || !word(s.codePointBefore(i)) || badgeEdge(rich,i,false))
                    && (end==s.length() || !word(s.codePointAt(end)) || badgeEdge(rich,end,true))) {
                if(found>=0)return null; // ambiguous alias/rank: never guess which span is the identity
                found=i;
            }
            i+=Character.charCount(s.codePointAt(i));
        }
        return found<0?null:new Parts(rich.slice(0,found),rich.slice(found,found+name.length()),rich.slice(found+name.length(),s.length()));
    }
    private static Parts teamParts(Text t,String name) {
        // Yarn 1.21.11 build.6: Team.decorateName = empty root + prefix/name/suffix.
        // Explicit component boundaries also work for adjacent alphabetic ranks.
        if(t!=null && t.getSiblings().size()==3) {
            var s=t.getSiblings(); var mid=read(s.get(1),t.getStyle());
            if(mid.plain.equalsIgnoreCase(name)) {
                var a=read(s.get(0),t.getStyle());var b=read(s.get(2),t.getStyle());
                if (read(t,t.getStyle()).plain.equals(a.plain+mid.plain+b.plain)) return new Parts(a,mid,b);
            }
        }
        return split(read(t,Style.EMPTY),name);
    }
    static Parts compose(String raw,Text displayed,Text team,Text tab,boolean decorations) {
        Rich fallback=literal(raw);
        if(fallback.empty())return new Parts(Rich.EMPTY,Rich.EMPTY,Rich.EMPTY);
        Parts t=teamParts(team,raw), d=displayed==team?t:teamParts(displayed,raw), b=split(read(tab,Style.EMPTY),raw);
        Rich name=fallback,p=Rich.EMPTY,s=Rich.EMPTY;
        if(t!=null){name=t.name.over(name);p=t.before;s=t.after;}
        if(d!=null){name=d.name.over(name);if(!p.substantive())p=d.before;else if(d!=t)p=mergeCanonical(p,d.before,true);
            if(!s.substantive())s=d.after;else if(d!=t)s=mergeCanonical(s,d.after,false);}
        if(b!=null) name=b.name.over(name);
        if(!decorations)return new Parts(Rich.EMPTY,name,Rich.EMPTY);
        if(b!=null) {
            if(!p.substantive())p=b.before;
            else p=mergeBadges(p,b.before,true);
            s=mergeBadges(s,b.after,false);
        }
        return new Parts(p,name,s);
    }
    static Parts compose(String raw, Text displayed, Text team, Text tab, boolean prefix, boolean suffix) {
        Parts all=compose(raw,displayed,team,tab,true);
        return new Parts(prefix?all.before:badgesOnly(all.before),all.name,suffix?all.after:badgesOnly(all.after));
    }

    /** Keep the supplied glyphs and their exact styles; never infer a voice state from RGB or fabricate a badge. */
    private static Rich badgesOnly(Rich text) {
        List<Badge> badges=badgeRanges(text);
        if(badges.isEmpty())return Rich.EMPTY;
        Rich out=Rich.EMPTY;
        for(Badge b:badges) {
            if(!out.empty() && b.leading()<b.start())out=out.plus(text.slice(b.leading(),b.start()));
            out=out.plus(text.slice(b.start(),b.end()));
        }
        // Keep one separator against the adjacent name without retaining a hidden rank's spaces.
        if(!out.empty() && !text.empty() && separator(text,0))out=text.slice(0,1).plus(out);
        if(!out.empty() && !text.empty() && separator(text,text.plain.length()-1))out=out.plus(text.slice(text.plain.length()-1,text.plain.length()));
        return out;
    }

    /** Display names, unlike TAB, are confirmed label components. A lexical title can
     * differ from the scoreboard title yet carry an attached, explicitly styled glyph. */
    private static Rich mergeCanonical(Rich base,Rich displayed,boolean beforeName) {
        Rich merged=mergeBadges(base,displayed,beforeName);
        if(merged.plain.equals(displayed.plain))return merged;
        var badges=badgesOnly(displayed);
        return badges.empty()?merged:mergeBadges(merged,badges,beforeName);
    }

    /** Keep canonical team rank/suffix, supplement only standalone icon tokens, never free-form TAB statistics. */
    private static Rich mergeBadges(Rich base,Rich tab,boolean beforeName) {
        if(tab.empty())return base;
        if(tab.plain.equals(base.plain))return tab.over(base);
        int trimA=0,trimB=base.plain.length();
        while(trimA<trimB && separator(base,trimA))trimA+=Character.charCount(base.plain.codePointAt(trimA));
        while(trimB>trimA){int i=base.plain.offsetByCodePoints(trimB,-1);if(!separator(base,i))break;trimB=i;}
        String trimmed=base.plain.substring(trimA,trimB);
        int at=trimmed.isEmpty()?-1:tab.plain.indexOf(trimmed);
        if(at>=0) {
            var left=tab.slice(0,at);var right=tab.slice(at+trimmed.length(),tab.plain.length());
            // A word substring isn't a confirmed duplicate rank.
            if(!(at>0 && word(tab.plain.codePointBefore(at)) && word(trimmed.codePointAt(0))
                    && !badgeEdge(tab,at,false))
                    && !(at+trimmed.length()<tab.plain.length() && word(tab.plain.codePointAt(at+trimmed.length())) && word(trimmed.codePointBefore(trimmed.length()))
                    && !badgeEdge(tab,at+trimmed.length(),true))) {
                if(!beforeName && iconsOnly(left) && !iconsOnly(right)) {
                    // Once the canonical suffix is matched, only contiguous badges directly
                    // after it belong to the label. Numeric/lexical TAB columns end that run.
                    right=leadingBadges(right);
                }
                if(iconsOnly(left) && iconsOnly(right)) {
                    Rich overlap=tab.slice(at,at+trimmed.length()).over(base.slice(trimA,trimB));
                    if(!left.substantive() && !right.substantive())return base.slice(0,trimA).plus(overlap).plus(base.slice(trimB,base.plain.length()));
                    return left.plus(overlap).plus(right);
                }
            }
        }
        boolean any=false; Rich extra=Rich.EMPTY; int lastIconEnd=-1;
        for(int i=0;i<tab.plain.length();) {
            int start=i;
            while(i<tab.plain.length() && separator(tab,i))i+=Character.charCount(tab.plain.codePointAt(i));
            int a=i;while(i<tab.plain.length() && !separator(tab,i))i+=Character.charCount(tab.plain.codePointAt(i));
            if(a==i)break;
            Rich tok=tab.slice(a,i);
            if(iconToken(tok)) {
                // A recorder status can change color while keeping its font and code point.
                // Conversely the same PUA code point in two font atlases can mean different things.
                int match=matchingBadge(base,tok);
                if(match>=0) {
                    int end=match+tok.plain.length();
                    base=base.slice(0,match).plus(tok.over(base.slice(match,end))).plus(base.slice(end,base.plain.length()));
                } else if(match==-1 && matchingBadge(extra,tok)==-1) {
                    extra=extra.plus(tab.slice(start,i));any=true;lastIconEnd=i;
                }
            }else if(!beforeName)break;
        }
        if(!any)return base;
        if(beforeName && lastIconEnd>=0){int end=lastIconEnd;while(end<tab.plain.length() && separator(tab,end))end+=Character.charCount(tab.plain.codePointAt(end));
            if(end==tab.plain.length())extra=extra.plus(tab.slice(lastIconEnd,end));}
        if(base.empty())return extra;
        // Ambiguous TAB words are discarded; preserve only the icon's original style.
        boolean gap=!Character.isWhitespace(base.plain.codePointBefore(base.plain.length()))&&!Character.isWhitespace(extra.plain.codePointAt(0));
        return base.plus(gap?literal(" "):Rich.EMPTY).plus(extra);
    }
    private static int matchingBadge(Rich base,Rich candidate) {
        int found=-1;
        for(Badge b:badgeRanges(base)) {
            if(b.end-b.start!=candidate.plain.length() || !base.plain.regionMatches(b.start,candidate.plain,0,candidate.plain.length()))continue;
            boolean sameFont=true;
            for(int i=0;i<candidate.plain.length();) {
                if(!candidate.styleAt(i).getFont().equals(base.styleAt(b.start+i).getFont())){sameFont=false;break;}
                i+=Character.charCount(candidate.plain.codePointAt(i));
            }
            if(sameFont){if(found!=-1)return -2;found=b.start;}
        }
        return found;
    }
    private static boolean badgeEdge(Rich value,int at,boolean start) {
        for(Badge b:badgeRanges(value))if((start?b.start:b.end)==at)return true;
        return false;
    }
    private static Rich leadingBadges(Rich v) {
        int end=0;
        for(int i=0;i<v.plain.length();) {
            while(i<v.plain.length() && separator(v,i))i+=Character.charCount(v.plain.codePointAt(i));
            int a=i;while(i<v.plain.length() && !separator(v,i))i+=Character.charCount(v.plain.codePointAt(i));
            if(a==i || !iconToken(v.slice(a,i)))break;
            end=i;
        }
        return v.slice(0,end);
    }
    record Badge(int leading,int start,int end) {}
    static List<Badge> badgeRanges(Rich v) {
        var ranges=new ArrayList<Badge>();
        for(int i=0;i<v.plain.length();) {
            int leading=i;
            while(i<v.plain.length() && separator(v,i))i+=Character.charCount(v.plain.codePointAt(i));
            int a=i;while(i<v.plain.length() && !separator(v,i))i+=Character.charCount(v.plain.codePointAt(i));
            if(a==i)break;
            if(iconToken(v.slice(a,i)))ranges.add(new Badge(leading,a,i));
            else {
                // In a canonical team suffix there need not be a space or a style
                // boundary between ordinary rank text and a PUA icon. Also preserve
                // a dedicated custom-font icon style run attached to that text.
                for(int pos=a;pos<i;) {
                    int start=pos,cp=v.plain.codePointAt(pos);
                    if(Character.getType(cp)==Character.PRIVATE_USE) {
                        do { pos+=Character.charCount(v.plain.codePointAt(pos)); }
                        while(pos<i && (Character.getType(v.plain.codePointAt(pos))==Character.PRIVATE_USE
                                || Character.getType(v.plain.codePointAt(pos))==Character.NON_SPACING_MARK));
                        ranges.add(new Badge(start==a?leading:start,start,pos));
                    } else if(!v.styleAt(pos).getFont().equals(StyleSpriteSource.DEFAULT)) {
                        StyleSpriteSource font=v.styleAt(pos).getFont();
                        do { pos+=Character.charCount(v.plain.codePointAt(pos)); }
                        while(pos<i && v.styleAt(pos).getFont().equals(font) && Character.getType(v.plain.codePointAt(pos))!=Character.PRIVATE_USE);
                        if(iconToken(v.slice(start,pos)))ranges.add(new Badge(start==a?leading:start,start,pos));
                    } else pos+=Character.charCount(cp);
                }
            }
        }
        return List.copyOf(ranges);
    }
    // Never bisect a standalone badge, including supplementary-plane/custom-space glyphs.
    static int badgeBoundary(List<Badge> ranges,int cut) {
        for(Badge b:ranges)if(cut>b.start && cut<b.end)return b.start;
        return cut;
    }
    // Retain already accepted decoration fragments, never re-read/reinterpret TAB.
    // The full styles and even custom whitespace inside each retained token survive.
    static Rich badgeTail(Rich v,List<Badge> ranges,int cut,int limit,boolean outerSpacing) {
        Rich out=Rich.EMPTY;Badge last=null;
        for(Badge b:ranges) {
            if(b.end<=cut)continue;
            if(limit--<=0)break;
            int a=out.empty() && !outerSpacing?b.start:Math.max(cut,b.leading);
            out=out.plus(v.slice(a,b.end));last=b;
        }
        if(outerSpacing && last!=null){
            int end=last.end;
            while(end<v.plain.length() && separator(v,end))end+=Character.charCount(v.plain.codePointAt(end));
            if(end==v.plain.length())out=out.plus(v.slice(last.end,end));
        }
        return out;
    }
    private static boolean iconsOnly(Rich v) {
        for(int i=0;i<v.plain.length();) {
            if(separator(v,i)){i+=Character.charCount(v.plain.codePointAt(i));continue;}
            int a=i;while(i<v.plain.length()&&!separator(v,i))i+=Character.charCount(v.plain.codePointAt(i));
            if(!iconToken(v.slice(a,i)))return false;
        }
        return true;
    }
    private static boolean separator(Rich v,int i){return Character.isWhitespace(v.plain.codePointAt(i)) && v.styleAt(i).getFont().equals(StyleSpriteSource.DEFAULT);}
    private static boolean iconToken(Rich v) {
        if(v.empty()||v.plain.codePointCount(0,v.plain.length())>12)return false;
        boolean icon=false;int ordinaryCustomLetters=0;
        for(int i=0;i<v.plain.length();){
            int cp=v.plain.codePointAt(i),type=Character.getType(cp);
            boolean special=type==Character.PRIVATE_USE||type==Character.OTHER_SYMBOL;
            if(!v.styleAt(i).getFont().equals(StyleSpriteSource.DEFAULT) && !Character.isDigit(cp)){
                // A custom font can map one ASCII letter to an icon. A word in a custom font is not a badge.
                if(Character.isLetter(cp) && ++ordinaryCustomLetters>1)return false;
                special=true;
            }
            if(special)icon=true;
            else if(cp!=0x200d && type!=Character.NON_SPACING_MARK)return false;
            i+=Character.charCount(cp);
        }
        return icon;
    }
}
