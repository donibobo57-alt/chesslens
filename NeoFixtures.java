package com.chesslens;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.util.*;
import javax.imageio.ImageIO;

/** Host-only reference renderer. Never used to draw or infer a live game position. */
public class NeoFixtures {
    static { ImageIO.setUseCache(false); }
    private static final Map<Character,BufferedImage> cache=new HashMap<>();
    public static int[] pixels(char piece,int size,int background,double scale,double dx,double dy) throws IOException {
        BufferedImage square=new BufferedImage(size,size,BufferedImage.TYPE_INT_RGB);
        Graphics2D g=square.createGraphics();g.setColor(new Color(background));g.fillRect(0,0,size,size);
        if(piece!='.') {
            BufferedImage art=cache.get(piece);
            if(art==null) {
                String name=(Character.isUpperCase(piece)?"w":"b")+Character.toLowerCase(piece)+".png";
                try(InputStream in=NeoFixtures.class.getResourceAsStream("/neo/"+name)) { art=ImageIO.read(in); }
                cache.put(piece,art);
            }
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            int extent=(int)Math.round(size*scale);
            g.drawImage(art,(int)Math.round((size-extent)/2.0+dx),(int)Math.round((size-extent)/2.0+dy),extent,extent,null);
        }
        g.dispose();int[] pixels=new int[32*32];
        for(int y=0;y<32;y++)for(int x=0;x<32;x++)pixels[y*32+x]=square.getRGB((int)((x+.5)*size/32),(int)((y+.5)*size/32));
        return pixels;
    }
    public static void main(String[] args) throws Exception {
        try(DataOutputStream out=new DataOutputStream(new BufferedOutputStream(new FileOutputStream(args[0])))) {
            out.writeInt(0x434c0002);out.writeInt(32);out.writeInt(13);
            for(char c:".PNBRQKpnbrqk".toCharArray()) {
                out.writeChar(c);out.writeInt(c=='.'?1:16);
                for(int bg:new int[]{0xebecd0,0x779556,0xf6f669,0xbaca44})for(int size:new int[]{96,160})for(double scale:new double[]{.96,1.0}) {
                    if(c=='.' && !(bg==0xebecd0 && size==96 && scale==.96))continue;
                    float[] f=SquareFeatures.INSTANCE.extract(pixels(c,size,bg,scale,0,0),false);
                    out.writeBoolean(false);out.writeInt(f.length);for(float value:f)out.writeFloat(value);
                }
            }
        }
        if(args.length>1)try(DataOutputStream out=new DataOutputStream(new BufferedOutputStream(new FileOutputStream(args[1])))) {
            String[] positions={
                "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1",
                "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq - 0 1",
                "r1bq1rk1/ppp2ppp/2np1n2/2b1p3/2B1P3/2NP1N2/PPP2PPP/R1BQ1RK1 w - - 0 1",
                "4k3/8/8/3pP3/8/8/8/4K3 w - d6 0 1"};
            out.writeInt(12);
            for(String fen:positions)for(boolean black:new boolean[]{false,true}) {
                char[] b=FenGenerator.INSTANCE.board(fen);out.writeBoolean(black);out.writeUTF(new String(b));
                for(int i=0;i<64;i++) {
                    int bg=(i/8+i%8)%2==0?0xebecd0:0x779556;
                    for(int pixel:pixels(b[black?63-i:i],117,bg,1,0,0))out.writeInt(pixel);
                }
            }
            for(int size:new int[]{73,137})for(int bg:new int[]{0xf6f669,0xbaca44}) {
                StringBuilder b=new StringBuilder();for(int i=0;i<64;i++)b.append(".PNBRQKpnbrqk".charAt(i%13));
                out.writeBoolean(false);out.writeUTF(b.toString());
                for(int i=0;i<64;i++)for(int pixel:pixels(b.charAt(i),size,bg,1,0,0))out.writeInt(pixel);
            }
        }
        System.out.println("Generated Neo reference templates (13 states; no model training)");
    }
}
