package io.antares.browser;

import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

final class Policy {
    static final long SESSION = -1, ALWAYS = 0;
    final Map<String,Long> bans = new ConcurrentHashMap<>();
    final Set<String> exceptions = Collections.newSetFromMap(new ConcurrentHashMap<String,Boolean>());
    private final Set<String> suffixes = new HashSet<>();

    static String domain(String name) {
        if (name == null || name.isEmpty()) return "";
        try {
            String d = IDN.toASCII(name, IDN.USE_STD3_ASCII_RULES).toLowerCase(Locale.ROOT);
            if (d.endsWith(".")) d = d.substring(0,d.length()-1);
            return d.length()>253 || d.endsWith(".") ? "" : d;
        } catch (IllegalArgumentException e) { return ""; }
    }
    static String host(String s) {
        if (s==null || s.indexOf('\\')>=0) return "";
        try {
            URI u = new URI(s);
            if (!"https".equalsIgnoreCase(u.getScheme()) || u.getRawAuthority()==null ||
                    u.getRawAuthority().contains("@") || u.getRawAuthority().contains("%")) return "";
            String a=u.getRawAuthority();
            int colon=a.indexOf(':');
            if (colon>=0) {
                int port=Integer.parseInt(a.substring(colon+1));
                if (port<1 || port>65535) return "";
                a=a.substring(0,colon);
            }
            return domain(a);
        } catch(Exception e){return "";}
    }
    static String clean(String url) {
        int q=url.indexOf('?'), hash=url.indexOf('#');
        if(q<0 || (hash>=0 && hash<q)) return url;
        String query=url.substring(q+1,hash<0?url.length():hash);
        StringBuilder out=new StringBuilder(url.substring(0,q));
        boolean first=true;
        for(String pair:query.split("&",-1)) {
            String key=pair.split("=",2)[0].toLowerCase(Locale.ROOT);
            if(key.equals("sig") || key.equals("signature") || key.equals("x-amz-signature") ||
               key.equals("state") || key.equals("code") || key.equals("id_token")) return url;
            if(key.startsWith("utm_") || key.equals("gclid") || key.equals("fbclid") ||
               key.equals("msclkid") || key.equals("mc_eid")) continue;
            out.append(first?'?':'&').append(pair);
            first=false;
        }
        if(hash>=0) out.append(url.substring(hash));
        return out.toString();
    }
    void loadSuffixes(InputStream in) throws IOException {
        try(BufferedReader r=new BufferedReader(new InputStreamReader(in,"UTF-8"))) {
            for(String line;(line=r.readLine())!=null;) {
                String prefix=line.startsWith("!")?"!":line.startsWith("*.")?"*.":"";
                String d=domain(line.substring(prefix.length()));
                if(!d.isEmpty()) suffixes.add(prefix+d);
            }
        }
    }
    String root(String d) {
        if(d.isEmpty() || d.matches("[0-9.]+") || suffixes.isEmpty()) return d;
        String[] a=d.split("[.]");
        String suffix="", previous="";
        for(int i=a.length-1;i>=0;i--) {
            String next=a[i]+(suffix.isEmpty()?"":"."+suffix);
            if(suffixes.contains("!"+next)) return next;
            if(i==a.length-1 || suffixes.contains(next) || suffixes.contains("*."+suffix))
                previous=i==0?"":a[i-1]+"."+next;
            suffix=next;
        }
        return previous;
    }
    String match(String host,long now) {
        for(String d=host;!d.isEmpty();) {
            Long expires=bans.get(d);
            if(expires!=null && (expires<=0 || expires>now)) return d;
            int split=d.indexOf('.');
            if(split<0 || host.matches("[0-9.]+")) break;
            d=d.substring(split+1);
        }
        return "";
    }
}
