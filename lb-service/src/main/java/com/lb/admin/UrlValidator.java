package com.lb.admin;
import com.lb.config.LbProperties;
import java.net.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/** Normalises backend URLs and blocks SSRF targets (cloud metadata / link-local always; private ranges when configured). */
@Component
public class UrlValidator {
  private final boolean allowPrivate;
  public UrlValidator(LbProperties props){ this.allowPrivate = props.admin().allowPrivateAddresses(); }

  public String normalize(String raw){
    URI u;
    try { u = new URI(raw.trim()); } catch (URISyntaxException e) { throw bad("Invalid URL"); }
    if (u.getScheme() == null || !(u.getScheme().equals("http") || u.getScheme().equals("https"))) throw bad("Only http/https URLs are allowed");
    if (u.getHost() == null) throw bad("URL must include a host");
    if (u.getUserInfo() != null) throw bad("Credentials in URL are not allowed");
    try {
      InetAddress a = InetAddress.getByName(u.getHost());
      if (a.isLinkLocalAddress() || a.isAnyLocalAddress() || a.isMulticastAddress()) throw bad("Address not allowed");
      if (!allowPrivate && (a.isLoopbackAddress() || a.isSiteLocalAddress())) throw bad("Private/loopback addresses are not allowed");
    } catch (UnknownHostException e) { throw bad("Unknown host"); }
    return u.getScheme() + "://" + u.getHost() + (u.getPort() == -1 ? "" : ":" + u.getPort());
  }
  private ResponseStatusException bad(String m){ return new ResponseStatusException(HttpStatus.BAD_REQUEST, m); }
}
