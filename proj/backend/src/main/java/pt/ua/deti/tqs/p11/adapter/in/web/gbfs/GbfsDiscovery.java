package pt.ua.deti.tqs.p11.adapter.in.web.gbfs;

import java.util.List;

/** Data of gbfs.json: where every other file of the feed is. */
public record GbfsDiscovery(List<Feed> feeds) {

  /** One file: its GBFS name and its absolute URL. */
  public record Feed(String name, String url) {}
}
