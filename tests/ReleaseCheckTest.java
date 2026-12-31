// SPDX-License-Identifier: GPL-3.0-or-later
package dev.inkdroid.nativehost;

import java.io.*;

public class ReleaseCheckTest {
    static int count;
    static void expect(boolean ok){if(!ok)throw new AssertionError("case "+(count+1));count++;}
    interface Op {void run()throws IOException;}
    static void bad(Op op)throws IOException{
        try {op.run();throw new AssertionError("Expected rejection");}
        catch(IOException ok){count++;}
    }
    static class Fake implements ReleaseCheck.Source {
        String location=ReleaseCheck.BASE+"tag/v0.1.1";
        String tag="v0.1.2";
        int calls;
        public String redirect()throws IOException{
            if(location==null)throw new IOException("offline");
            return location;
        }
        public String apiTag()throws IOException{
            calls++;
            if(tag==null)throw new IOException("offline");
            return tag;
        }
    }
    public static void main(String[] args)throws Exception{
        Fake f=new Fake();
        ReleaseCheck.Update u=ReleaseCheck.check("0.1.0",f);
        expect(u.version.equals("0.1.1"));
        expect(u.apk.equals("https://github.com/everettjf/InkDroid/releases/download/v0.1.1/InkDroid-0.1.1.apk"));
        expect(u.page.equals(f.location));
        expect(ReleaseCheck.check("0.1.1",f)==null);
        expect(ReleaseCheck.check("0.2.0",f)==null);
        expect(f.calls==0);
        expect(ReleaseCheck.newer("0.10.0","0.9.99"));
        expect(ReleaseCheck.newer("1.0.0","0.99.99"));
        expect(ReleaseCheck.newer("0.1.10","0.1.9"));
        expect(ReleaseCheck.newer("0.1.4294967296","0.1.101"));
        expect(!ReleaseCheck.newer("0.1.9","0.1.10"));
        expect(ReleaseCheck.fromLocation("/everettjf/InkDroid/releases/tag/v2.0.1").equals("2.0.1"));
        for(String text:new String[]{"v1.2.3-beta","1.2.3","v1.0","v1.0.1/other","v01.0.1",
                "v1.2.3?url=foo","v1.2.3#foo","v1.2.3%2f","v1.2.3\n","v99999999999.0.0","v-1.0.0","",null})
            bad(()->ReleaseCheck.parseTag(text));
        for(String text:new String[]{"https://example.com/everettjf/InkDroid/releases/tag/v1.2.3",
                "http://github.com/everettjf/InkDroid/releases/tag/v1.2.3",
                "https://github.com/other/InkDroid/releases/tag/v1.2.3","//github.com/everettjf/InkDroid/releases/tag/v1.2.3",null})
            bad(()->ReleaseCheck.fromLocation(text));
        f.location="unexpected";
        expect(ReleaseCheck.check("0.1.1",f).version.equals("0.1.2"));
        f.location=null;
        expect(ReleaseCheck.check("0.1.2",f)==null);
        expect(f.calls==2);
        f.tag="v0.1.3-rc1";
        bad(()->ReleaseCheck.check("0.1.1",f));
        f.tag=null;
        bad(()->ReleaseCheck.check("0.1.1",f));
        long day=ReleaseCheck.DAY,now=3*day;
        expect(ReleaseCheck.due(now,0));
        expect(!ReleaseCheck.due(now,now-day+1));
        expect(ReleaseCheck.due(now,now-day));
        expect(ReleaseCheck.due(now,now+1));
        expect(!ReleaseCheck.offer("1",false,"1","",0,now));
        expect(!ReleaseCheck.offer("1",false,"","1",now+day,now));
        expect(ReleaseCheck.offer("1",false,"","1",now,now));
        expect(ReleaseCheck.offer("1",true,"1","1",now+day,now));
        expect(ReleaseCheck.offer("2",false,"1","1",now+day,now));
        expect(ReleaseCheck.read(new ByteArrayInputStream(new byte[262144])).length()==262144);
        bad(()->ReleaseCheck.read(new ByteArrayInputStream(new byte[262145])));
        System.out.println(count+" update checks passed");
        if(args.length>0){
            String live=ReleaseCheck.fromLocation(ReleaseCheck.latestRedirect());
            expect(live.equals(args[0]));
            expect(ReleaseCheck.available(new ReleaseCheck.Update(live)));
            System.out.println("GitHub latest and APK verified: "+live);
        }
    }
}
