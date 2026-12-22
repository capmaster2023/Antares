package io.antares.browser;
import java.io.*;
public class PolicyTest {
    public static void main(String[] args) throws Exception {
        Policy p=new Policy();
        p.loadSuffixes(new FileInputStream("build/assets/psl.txt"));
        assert p.root("www.bbc.co.uk").equals("bbc.co.uk");
        assert p.root("s.alice.github.io").equals("alice.github.io");
        assert p.root("co.uk").isEmpty();
        assert p.root("www.city.kawasaki.jp").equals("city.kawasaki.jp");
        assert Policy.host("https://École.ca./").equals("xn--cole-9oa.ca");
        for(String bad:new String[]{"javascript:alert(1)","file:///a","https://ok@evil.com","https://site.org\\@bad.ca","https://%65vil.org","http://plain.ca"})
            assert Policy.host(bad).isEmpty();
        assert Policy.clean("https://a.ca/?utm_id=5&a=%2B&a=2&gclid=3#top").equals("https://a.ca/?a=%2B&a=2#top");
        assert Policy.clean("https://a.ca/?fbclid=c#ok").equals("https://a.ca/#ok");
        String signed="https://a.ca/?utm_id=5&state=x";
        assert Policy.clean(signed).equals(signed);
        p.bans.put("example.com",100L);
        assert !p.match("www.example.com",99).isEmpty();
        assert p.match("example.com",100).isEmpty();
        assert p.match("notexample.com",99).isEmpty();
        assert p.match("example.com.ca",99).isEmpty();
        p.bans.put("test.ca",Policy.SESSION);
        assert !p.match("test.ca",500).isEmpty();
        System.out.println("Tests des règles réussis");
    }
}
