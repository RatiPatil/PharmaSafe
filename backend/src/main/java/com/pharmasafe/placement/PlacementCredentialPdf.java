package com.pharmasafe.placement;

import java.io.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import org.apache.pdfbox.pdmodel.*;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.*;

/** One confidential, print-ready page per student. Never archive plaintext credentials. */
final class PlacementCredentialPdf {
 private PlacementCredentialPdf(){}
 static byte[] render(List<Map<String,Object>> receipts) throws IOException {
  try(var doc=new PDDocument();var out=new ByteArrayOutputStream()){
   var resource=PlacementCredentialPdf.class.getResourceAsStream("/org/apache/pdfbox/resources/ttf/LiberationSans-Regular.ttf");
   if(resource==null)throw new IOException("Credential PDF font unavailable");
   PDFont font;try(resource){font=PDType0Font.load(doc,resource,true);}
   String date=LocalDate.now(ZoneId.of("Asia/Kolkata")).format(DateTimeFormatter.ofPattern("dd MMM uuuu",Locale.ENGLISH));
   for(var r:receipts){
    var page=new PDPage(PDRectangle.A4);doc.addPage(page);
    try(var s=new PDPageContentStream(doc,page)){
     s.setNonStrokingColor(new java.awt.Color(18,48,71));s.addRect(0,700,595,142);s.fill();
     write(s,font,25,38,775,"PharmaSafe Careers",255,255,255);
     write(s,font,12,38,748,"COLLEGE PLACEMENT ACCESS  |  CONFIDENTIAL",174,230,223);
     write(s,font,11,38,722,"Issued "+date,255,255,255);
     float y=663;y=field(s,font,"COLLEGE",r.get("collegeName"),y);y=field(s,font,"STUDENT NAME",r.get("studentName"),y);y=field(s,font,"ACADEMIC STUDENT ID",r.get("studentCode"),y);
     s.setNonStrokingColor(new java.awt.Color(227,245,240));s.addRect(38,y-125,519,142);s.fill();
     write(s,font,11,54,y-5,"PLACEMENT LOGIN ID",18,48,71);write(s,font,Math.min(17,480000/font.getStringWidth(String.valueOf(r.get("loginId")))),54,y-29,String.valueOf(r.get("loginId")),18,48,71);
     write(s,font,11,54,y-65,"INITIAL PASSWORD",18,48,71);write(s,font,17,54,y-89,String.valueOf(r.get("initialPassword")),18,48,71);
     y-=160;write(s,font,14,38,y,"How to sign in",18,48,71);
     write(s,font,11,38,y-24,"1. Open PharmaSafe and select Careers & placement.",40,62,78);
     write(s,font,11,38,y-42,"2. Choose Student sign in and enter the placement ID and password.",40,62,78);
     write(s,font,11,38,y-60,"3. Contact your college if you need a replacement password.",40,62,78);
     write(s,font,10,38,90,"Private: share only with the named student. Do not publish or circulate.",115,55,45);
     write(s,font,10,38,73,"A replacement password invalidates the previous placement access.",115,55,45);
     write(s,font,10,38,55,"Academic login credentials remain unchanged.",40,62,78);
    }
   }
   doc.getDocumentInformation().setTitle("PharmaSafe Careers - Confidential placement credentials");doc.save(out);return out.toByteArray();
  }
 }
 private static float field(PDPageContentStream s,PDFont f,String label,Object value,float y)throws IOException{
  write(s,f,10,38,y,label,79,103,117);String v=safe(f,Objects.toString(value,""));
  float size=14;List<String> lines;
  while(true){lines=new ArrayList<>();StringBuilder line=new StringBuilder();for(int cp:v.codePoints().toArray()){String ch=new String(Character.toChars(cp));if(f.getStringWidth(line+ch)*size/1000>515&&line.length()>0){lines.add(line.toString());line.setLength(0);}line.append(ch);}lines.add(line.toString());if(lines.size()<=3||size<=4)break;size-=0.5f;}
  for(String line:lines){y-=size+4;write(s,f,size,38,y,line,18,48,71);}return y-26;
 }
 private static String safe(PDFont f,String value)throws IOException{StringBuilder b=new StringBuilder();for(int cp:value.codePoints().toArray()){if(Character.isISOControl(cp))continue;String ch=new String(Character.toChars(cp));try{f.getStringWidth(ch);b.append(ch);}catch(IllegalArgumentException e){b.append("[U+").append(Integer.toHexString(cp).toUpperCase(Locale.ROOT)).append("]");}}return b.toString();}
 private static void write(PDPageContentStream s,PDFont f,float size,float x,float y,String text,int r,int g,int b)throws IOException{s.beginText();s.setNonStrokingColor(new java.awt.Color(r,g,b));s.setFont(f,size);s.newLineAtOffset(x,y);s.showText(safe(f,text));s.endText();}
}
