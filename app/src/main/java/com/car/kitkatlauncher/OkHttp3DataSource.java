package com.car.kitkatlauncher;

import android.net.Uri;

import com.google.android.exoplayer2.C;
import com.google.android.exoplayer2.upstream.BaseDataSource;
import com.google.android.exoplayer2.upstream.DataSpec;
import com.google.android.exoplayer2.upstream.HttpDataSource;

import java.io.IOException;
import java.io.InputStream;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import okhttp3.Call;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * ExoPlayer HttpDataSource backed by OkHttp 3.12.13 + TlsHelper (Conscrypt + modern Root CAs)
 * so HTTPS streaming works reliably on Android 4.1-4.4.4.
 */
public final class OkHttp3DataSource extends BaseDataSource implements HttpDataSource {

    public static final class Factory implements HttpDataSource.Factory {
        private final Call.Factory callFactory;
        private final String userAgent;
        private final RequestProperties defaultRequestProperties = new RequestProperties();

        public Factory(OkHttpClient client, String userAgent) {
            this.callFactory = client;
            this.userAgent = userAgent;
        }

        @Override
        public HttpDataSource createDataSource() {
            return new OkHttp3DataSource(callFactory, userAgent, defaultRequestProperties);
        }

        @Override
        public HttpDataSource.Factory setDefaultRequestProperties(Map<String, String> defaultRequestProperties) {
            this.defaultRequestProperties.clearAndSet(defaultRequestProperties);
            return this;
        }
    }

    private final Call.Factory callFactory;
    private final String userAgent;
    private final RequestProperties defaultRequestProperties;
    private final RequestProperties requestProperties = new RequestProperties();

    private DataSpec dataSpec;
    private Response response;
    private InputStream responseByteStream;
    private boolean opened;
    private long bytesToRead;
    private long bytesRead;

    private OkHttp3DataSource(
            Call.Factory callFactory,
            String userAgent,
            RequestProperties defaultRequestProperties) {
        super(true);
        this.callFactory = callFactory;
        this.userAgent = userAgent;
        this.defaultRequestProperties = defaultRequestProperties;
    }

    @Override
    public Uri getUri() {
        if (response != null) {
            return Uri.parse(response.request().url().toString());
        }
        return dataSpec != null ? dataSpec.uri : null;
    }

    @Override
    public int getResponseCode() {
        return response != null ? response.code() : -1;
    }

    @Override
    public Map<String, List<String>> getResponseHeaders() {
        return response != null ? response.headers().toMultimap() : Collections.emptyMap();
    }

    @Override
    public void setRequestProperty(String name, String value) {
        requestProperties.set(name, value);
    }

    @Override
    public void clearRequestProperty(String name) {
        requestProperties.remove(name);
    }

    @Override
    public void clearAllRequestProperties() {
        requestProperties.clear();
    }

    @Override
    public long open(DataSpec dataSpec) throws HttpDataSourceException {
        this.dataSpec = dataSpec;
        this.bytesRead = 0L;
        this.bytesToRead = 0L;
        transferInitializing(dataSpec);

        Request request = makeRequest(dataSpec);
        Response response;
        try {
            response = callFactory.newCall(request).execute();
            this.response = response;
        } catch (IOException e) {
            throw HttpDataSourceException.createForIOException(e, dataSpec, HttpDataSourceException.TYPE_OPEN);
        }

        int responseCode = response.code();
        if (!response.isSuccessful()) {
            Map<String, List<String>> headers = response.headers().toMultimap();
            String message = response.message();
            closeConnectionQuietly();
            throw new InvalidResponseCodeException(
                    responseCode, message, null, headers, dataSpec, new byte[0]);
        }

        ResponseBody body = response.body();
        if (body == null) {
            closeConnectionQuietly();
            throw new HttpDataSourceException(
                    "Empty response body", dataSpec, HttpDataSourceException.TYPE_OPEN);
        }
        this.responseByteStream = body.byteStream();

        long skipBytes = (responseCode == 200 && dataSpec.position > 0L) ? dataSpec.position : 0L;
        if (skipBytes > 0L) {
            byte[] skipBuf = new byte[4096];
            try {
                while (skipBytes > 0L) {
                    int r = responseByteStream.read(skipBuf, 0, (int) Math.min(skipBuf.length, skipBytes));
                    if (r == -1) {
                        closeConnectionQuietly();
                        throw new HttpDataSourceException(
                                "End of stream during skip", dataSpec, HttpDataSourceException.TYPE_OPEN);
                    }
                    skipBytes -= r;
                }
            } catch (IOException e) {
                closeConnectionQuietly();
                throw HttpDataSourceException.createForIOException(e, dataSpec, HttpDataSourceException.TYPE_OPEN);
            }
        }

        long contentLength = body.contentLength();
        if (dataSpec.length != C.LENGTH_UNSET) {
            bytesToRead = dataSpec.length;
        } else if (contentLength != -1L) {
            bytesToRead = (responseCode == 200 && dataSpec.position > 0L)
                    ? Math.max(0L, contentLength - dataSpec.position)
                    : contentLength;
        } else {
            bytesToRead = C.LENGTH_UNSET;
        }

        opened = true;
        transferStarted(dataSpec);
        return bytesToRead;
    }

    @Override
    public int read(byte[] buffer, int offset, int length) throws HttpDataSourceException {
        if (length == 0) {
            return 0;
        }
        if (bytesToRead != C.LENGTH_UNSET) {
            long bytesRemaining = bytesToRead - bytesRead;
            if (bytesRemaining == 0) {
                return C.RESULT_END_OF_INPUT;
            }
            length = (int) Math.min(length, bytesRemaining);
        }

        try {
            int read = responseByteStream.read(buffer, offset, length);
            if (read == -1) {
                return C.RESULT_END_OF_INPUT;
            }
            bytesRead += read;
            bytesTransferred(read);
            return read;
        } catch (IOException e) {
            throw HttpDataSourceException.createForIOException(
                    e, dataSpec, HttpDataSourceException.TYPE_READ);
        }
    }

    @Override
    public void close() {
        if (opened) {
            opened = false;
            transferEnded();
            closeConnectionQuietly();
        }
        dataSpec = null;
    }

    private Request makeRequest(DataSpec dataSpec) {
        Request.Builder builder = new Request.Builder().url(dataSpec.uri.toString());

        Map<String, String> headers = new HashMap<>();
        if (defaultRequestProperties != null) {
            headers.putAll(defaultRequestProperties.getSnapshot());
        }
        headers.putAll(requestProperties.getSnapshot());
        headers.putAll(dataSpec.httpRequestHeaders);

        for (Map.Entry<String, String> entry : headers.entrySet()) {
            builder.header(entry.getKey(), entry.getValue());
        }
        if (userAgent != null && !headers.containsKey("User-Agent")) {
            builder.header("User-Agent", userAgent);
        }
        if (!dataSpec.isFlagSet(DataSpec.FLAG_ALLOW_GZIP) && !headers.containsKey("Accept-Encoding")) {
            builder.header("Accept-Encoding", "identity");
        }

        if (dataSpec.position != 0L || dataSpec.length != C.LENGTH_UNSET) {
            String range = "bytes=" + dataSpec.position + "-";
            if (dataSpec.length != C.LENGTH_UNSET) {
                range += (dataSpec.position + dataSpec.length - 1L);
            }
            builder.header("Range", range);
        }

        RequestBody body = null;
        if (dataSpec.httpBody != null) {
            body = RequestBody.create(null, dataSpec.httpBody);
        } else if (dataSpec.httpMethod == DataSpec.HTTP_METHOD_POST) {
            body = RequestBody.create(null, new byte[0]);
        }
        builder.method(dataSpec.getHttpMethodString(), body);
        return builder.build();
    }

    private void closeConnectionQuietly() {
        if (response != null) {
            try {
                response.close();
            } catch (Exception ignored) {
            }
            response = null;
        }
        responseByteStream = null;
    }
}
