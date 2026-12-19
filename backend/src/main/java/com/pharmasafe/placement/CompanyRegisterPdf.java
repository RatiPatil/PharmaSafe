package com.pharmasafe.placement;

import java.io.*;
import java.util.*;
import org.apache.pdfbox.pdmodel.*;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.*;

/** Two-column paginated company dossiers, including long recruitment notes. */
final class CompanyRegisterPdf {
  private CompanyRegisterPdf(){}
  static byte[] render(List<Map<String,Object>> companies)throws IOException{
    try(var doc=new PDDocument();var out=new ByteArrayOutputStream()){
      PDFont font=PDType0Font.load(doc,Objects.requireNonNull(CompanyRegisterPdf.class.getResourceAsStream("/org/apache/pdfbox/resources/ttf/LiberationSans-Regular.ttf")),true);
      String[] fields={"name","status","address","website","hr_name","hr_email","hr_phone","description","recruitment_details","eligibility","hiring_information","colleges","domains"};
      for(var company:companies){
        var lines=new ArrayList<String[]>();
        for(String key:fields){
          String value=Objects.toString(company.get(key),"Not recorded");var line=new StringBuilder();boolean first=true;
          for(int cp:value.codePoints().toArray()){
            String ch=Character.isISOControl(cp)?" ":new String(Character.toChars(cp));try{font.getStringWidth(ch);}catch(IllegalArgumentException ex){ch="[U+"+Integer.toHexString(cp)+"]";}
            if(font.getStringWidth(line+ch)*10/1000>350&&line.length()>0){lines.add(new String[]{first?key.replace('_',' '):"",line.toString()});first=false;line.setLength(0);}line.append(ch);
          }
          lines.add(new String[]{first?key.replace('_',' '):"",line.toString()});
        }
        for(int offset=0;offset<lines.size();offset+=39){
          var page=new PDPage(PDRectangle.A4);doc.addPage(page);
          try(var stream=new PDPageContentStream(doc,page)){
            stream.setNonStrokingColor(new java.awt.Color(18,48,71));stream.addRect(0,758,595,84);stream.fill();
            write(stream,font,18,32,800,"PharmaSafe | Company register",true);
            write(stream,font,10,32,777,"Authorized recruitment records",true);
            float y=735;
            for(int j=offset;j<Math.min(offset+39,lines.size());j++){
              String[] row=lines.get(j);stream.setNonStrokingColor(j%2==0?new java.awt.Color(240,244,248):java.awt.Color.WHITE);stream.addRect(32,y-16,531,17);stream.fill();
              write(stream,font,10,38,y-11,row[0],false);write(stream,font,10,180,y-11,row[1],false);y-=17;
            }
            write(stream,font,10,32,35,"Page "+doc.getNumberOfPages(),false);
          }
        }
      }
      doc.getDocumentInformation().setTitle("PharmaSafe company register");doc.save(out);return out.toByteArray();
    }
  }
  private static void write(PDPageContentStream s,PDFont f,float size,float x,float y,String text,boolean white)throws IOException{
    s.beginText();s.setFont(f,size);if(white)s.setNonStrokingColor(java.awt.Color.WHITE);else s.setNonStrokingColor(new java.awt.Color(23,43,62));s.newLineAtOffset(x,y);s.showText(text);s.endText();
  }
}
