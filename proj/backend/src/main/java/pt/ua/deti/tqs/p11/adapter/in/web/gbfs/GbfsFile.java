package pt.ua.deti.tqs.p11.adapter.in.web.gbfs;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * The envelope every GBFS v3.0 file has.
 *
 * @param lastUpdated when the data was produced, in RFC 3339 (GBFS v3.0 no longer uses POSIX time)
 * @param ttl seconds clients may keep the file before fetching it again; 0 means always fetch
 */
public record GbfsFile<T>(
    @JsonProperty("last_updated") String lastUpdated, int ttl, String version, T data) {}
