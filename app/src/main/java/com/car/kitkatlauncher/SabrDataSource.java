package com.car.kitkatlauncher;

import android.net.Uri;

import com.google.android.exoplayer2.C;
import com.google.android.exoplayer2.upstream.BaseDataSource;
import com.google.android.exoplayer2.upstream.DataSpec;
import com.google.android.exoplayer2.upstream.HttpDataSource;

import java.io.IOException;
import java.util.Collections;

/** Đưa {@link SabrAudio} vào ExoPlayer như một tệp nhạc bình thường. */
final class SabrDataSource extends BaseDataSource {

    /** Chỉ là tên gọi, không phải địa chỉ mạng thật. */
    static final Uri ANY_URI = Uri.parse("sabr://audio");

    private final SabrAudio audio;
    private Uri uri;
    private long position;
    private long remaining;
    private DataSpec dataSpec;

    SabrDataSource(SabrAudio audio) {
        super(true);
        this.audio = audio;
    }

    @Override
    public long open(DataSpec spec) {
        transferInitializing(spec);
        dataSpec = spec;
        uri = spec.uri;
        position = spec.position;
        remaining = spec.length != C.LENGTH_UNSET ? spec.length : Math.max(0L, audio.length() - position);
        transferStarted(spec);
        return remaining;
    }

    @Override
    public int read(byte[] buffer, int offset, int length) throws IOException {
        if (length == 0) return 0;
        if (remaining == 0L) return C.RESULT_END_OF_INPUT;
        int count;
        try {
            count = audio.read(position, buffer, offset, (int) Math.min(length, remaining));
        } catch (SabrAudio.RejectedException rejected) {
            // Báo như một link bị từ chối, để trình phát ngừng thử lại và app xin link khác.
            throw new HttpDataSource.InvalidResponseCodeException(403, rejected.getMessage(), rejected,
                    Collections.emptyMap(), dataSpec, new byte[0]);
        }
        if (count < 0) return C.RESULT_END_OF_INPUT;
        position += count;
        remaining -= count;
        bytesTransferred(count);
        return count;
    }

    @Override
    public Uri getUri() {
        return uri;
    }

    @Override
    public void close() {
        if (uri == null) return;
        uri = null;
        transferEnded();
    }
}
