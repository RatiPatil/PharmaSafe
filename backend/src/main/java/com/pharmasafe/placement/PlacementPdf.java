package com.pharmasafe.placement;
import java.io.*;
import java.util.*;
import org.apache.pdfbox.pdmodel.*;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.*;
final class PlacementPdf {
  private PlacementPdf(){}
  static byte[] render(String title,Map<String,Object> fields) throws IOException {
    try(var doc=new PDDocument();var out=new ByteArrayOutputStream()){
      var resource=PlacementPdf.class.getResourceAsStream("/org/apache/pdfbox/resources/ttf/LiberationSans-Regular.ttf");
      if(resource==null)throw new IOException("Report font unavailable");
      PDFont font;try(resource){font=PDType0Font.load(doc,resource,true);}
      var lines=new ArrayList<String>();lines.add("PharmaSafe Careers | "+title);lines.add("");
      fields.forEach((k,v)->{lines.add(k.replace('_',' ').toUpperCase(Locale.ROOT));String value=String.valueOf(v==null?"":v);for(String line:value.split("\\R",-1)){
        StringBuilder current=new StringBuilder();for(int cp:line.codePoints().toArray()){if(cp<32)continue;String ch=new String(Character.toChars(cp));try{font.getStringWidth(ch);}catch(Exception e){ch="[U+"+Integer.toHexString(cp).toUpperCase(Locale.ROOT)+"]";}if(fontWidth(font,current.toString()+ch)>520&&current.length()>0){lines.add(current.toString());current.setLength(0);}current.append(ch);}lines.add(current.toString());}lines.add("");});
      for(int i=0;i<lines.size();i+=48){var page=new PDPage(PDRectangle.A4);doc.addPage(page);try(var stream=new PDPageContentStream(doc,page)){stream.beginText();stream.setFont(font,11);stream.setLeading(15);stream.newLineAtOffset(38,795);for(int j=i;j<Math.min(i+48,lines.size());j++){stream.showText(lines.get(j));stream.newLine();}stream.endText();}}
      doc.getDocumentInformation().setTitle(title);doc.save(out);return out.toByteArray();
    }
  }
  private static float fontWidth(PDFont font,String s){try{return font.getStringWidth(s)*11/1000;}catch(IOException e){throw new UncheckedIOException(e);}}
}
