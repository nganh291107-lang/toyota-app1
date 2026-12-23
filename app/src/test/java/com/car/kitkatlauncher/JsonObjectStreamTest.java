package com.car.kitkatlauncher;

import org.json.JSONObject;
import org.junit.Test;

import java.io.EOFException;
import java.io.Reader;
import java.io.StringReader;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.fail;

public class JsonObjectStreamTest {

    private static final String JSON = "{\"note\": \"elements\", \"meta\": {\"elements\": 3},\n"
            + " \"elements\" : [\n {\"id\": 1, \"tags\": {\"name\": \"a } \\\" { b\"}}, {\"id\":2,\"geometry\":[{\"lat\":1},{\"lat\":2}]}\n,"
            + "{} ], \"after\": {\"id\": 9}}";

    /** Trả từng ký tự một, như mạng chậm. */
    private static Reader slow(String text) {
        return new StringReader(text) {
            @Override
            public int read(char[] buffer, int off, int len) throws java.io.IOException {
                return super.read(buffer, off, Math.min(1, len));
            }
        };
    }

    @Test
    public void givesEachElementOnce() throws Exception {
        for (Reader in : new Reader[]{new StringReader(JSON), slow(JSON)}) {
            JsonObjectStream elements = JsonObjectStream.ofArray(in, "elements");
            JSONObject first = new JSONObject(elements.next());
            assertEquals(1, first.getInt("id"));
            assertEquals("a } \" { b", first.getJSONObject("tags").getString("name"));
            assertEquals(2, new JSONObject(elements.next()).getJSONArray("geometry").length());
            assertEquals("{}", elements.next());
            assertNull(elements.next());
            assertNull(elements.next());
        }
    }

    @Test
    public void reportsMissingArrayAndCutDownloads() throws Exception {
        try {
            JsonObjectStream.ofArray(new StringReader("{\"remark\":\"runtime error\"}"), "elements");
            fail();
        } catch (EOFException expected) {
            // máy chủ báo lỗi thay vì trả dữ liệu
        }
        JsonObjectStream elements = JsonObjectStream.ofArray(
                new StringReader(JSON.substring(0, JSON.indexOf("\"geometry"))), "elements");
        elements.next();
        try {
            elements.next();
            fail();
        } catch (EOFException expected) {
            // đứt mạng giữa chừng
        }
    }
}
