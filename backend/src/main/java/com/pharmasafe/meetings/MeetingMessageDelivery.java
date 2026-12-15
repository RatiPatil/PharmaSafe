package com.pharmasafe.meetings;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

@Service
public class MeetingMessageDelivery {
  private final ObjectProvider<JavaMailSender> mail;
  @Value("${app.access.mail-from:}") private String from;
  @Value("${meetings.twilio.account-sid:}") private String sid;
  @Value("${meetings.twilio.auth-token:}") private String token;
  @Value("${meetings.twilio.sms-from:}") private String smsFrom;
  @Value("${meetings.twilio.whatsapp-from:}") private String whatsappFrom;
  private final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
  public MeetingMessageDelivery(ObjectProvider<JavaMailSender> mail){this.mail=mail;}
  public boolean configured(String channel){
    return switch(channel){
      case "EMAIL" -> !from.isBlank()&&mail.getIfAvailable()!=null;
      case "SMS" -> sid.matches("AC[a-fA-F0-9]{32}")&&!token.isBlank()&&!smsFrom.isBlank();
      case "WHATSAPP" -> sid.matches("AC[a-fA-F0-9]{32}")&&!token.isBlank()&&!whatsappFrom.isBlank();
      default -> false;
    };
  }
  public void send(String channel,String recipient,String subject,String message)throws Exception{
    if(!configured(channel))throw new IllegalStateException("Communication provider is not configured");
    if("EMAIL".equals(channel)){
      if(recipient==null||!recipient.contains("@"))throw new IllegalArgumentException("No valid email address");
      var email=new SimpleMailMessage();email.setTo(recipient);email.setFrom(from);email.setSubject(subject);email.setText(message);mail.getObject().send(email);return;
    }
    String phone=recipient==null?"":recipient.replaceAll("[ ()-]","");
    if(!phone.matches("\\+[1-9][0-9]{7,14}"))throw new IllegalArgumentException("Mobile number must include its country code");
    String sender="SMS".equals(channel)?smsFrom:whatsappFrom;
    if("WHATSAPP".equals(channel)){phone="whatsapp:"+phone;if(!sender.startsWith("whatsapp:"))sender="whatsapp:"+sender;}
    String body="From="+encode(sender)+"&To="+encode(phone)+"&Body="+encode(message);
    var request=HttpRequest.newBuilder(URI.create("https://api.twilio.com/2010-04-01/Accounts/"+sid+"/Messages.json")).timeout(Duration.ofSeconds(12))
      .header("Authorization","Basic "+Base64.getEncoder().encodeToString((sid+":"+token).getBytes(StandardCharsets.UTF_8)))
      .header("Content-Type","application/x-www-form-urlencoded").POST(HttpRequest.BodyPublishers.ofString(body)).build();
    int status=http.send(request,HttpResponse.BodyHandlers.discarding()).statusCode();
    if(status<200||status>=300)throw new IllegalStateException("Messaging provider rejected the request");
  }
  private static String encode(String value){return URLEncoder.encode(value,StandardCharsets.UTF_8);}
}
