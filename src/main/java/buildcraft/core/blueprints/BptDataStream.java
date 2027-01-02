/**
 * Copyright (c) 2011-2017, SpaceToad and the BuildCraft Team http://www.mod-buildcraft.com
 * <p/>
 * BuildCraft is distributed under the terms of the Minecraft Mod Public License 1.0, or MMPL. Please check the contents
 * of the license located in http://www.mod-buildcraft.com/MMPL-1.0.txt
 */
package buildcraft.core.blueprints;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.EOFException;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;

public class BptDataStream implements DataInput, DataOutput {

    public boolean isFirst = true;
    private Writer writer;
    private Reader reader;

    public BptDataStream(Writer writer) {
        this.writer = writer;
    }

    public BptDataStream(Reader reader) {
        this.reader = reader;
    }

    @Override
    public void readFully(byte[] b) throws IOException {
        readFully(b, 0, b.length);
    }

    @Override
    public void readFully(byte[] b, int off, int len) throws IOException {
        // A single read() call is allowed to return fewer characters than asked for, and a truncated file has to be
        // reported instead of being silently padded with zeroes.
        for (int i = 0; i < len; ++i) {
            b[off + i] = (byte) readCharCode();
        }
    }

    @Override
    public int skipBytes(int n) throws IOException {
        int skipped = 0;

        while (skipped < n && reader.read() >= 0) {
            ++skipped;
        }

        return skipped;
    }

    /** Reads a single character, reporting the end of the stream as an {@link EOFException}. */
    private int readCharCode() throws IOException {
        int i = reader.read();

        if (i < 0) {
            throw new EOFException("Unexpected end of the blueprint file");
        }

        return i;
    }

    private static long parseLong(String value) throws IOException {
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException e) {
            throw new IOException("Invalid number '" + value + "' in the blueprint file", e);
        }
    }

    private static double parseDouble(String value) throws IOException {
        try {
            return Double.parseDouble(value);
        } catch (NumberFormatException e) {
            throw new IOException("Invalid number '" + value + "' in the blueprint file", e);
        }
    }

    @Override
    public boolean readBoolean() throws IOException {
        String s = readUTF();

        return "T".equals(s);
    }

    @Override
    public byte readByte() throws IOException {
        return (byte) readLong();
    }

    @Override
    public int readUnsignedByte() throws IOException {
        return (int) (readLong() & 0xFF);
    }

    @Override
    public short readShort() throws IOException {
        return (short) readLong();
    }

    @Override
    public int readUnsignedShort() throws IOException {
        return (int) (readLong() & 0xFFFF);
    }

    @Override
    public char readChar() throws IOException {
        String str = readUTF();

        if (str.isEmpty()) {
            throw new IOException("Empty character attribute in the blueprint file");
        }

        return str.charAt(0);
    }

    @Override
    public int readInt() throws IOException {
        return (int) readLong();
    }

    @Override
    public long readLong() throws IOException {
        StringBuilder builder = new StringBuilder();

        while (true) {
            int i = reader.read();
            if (i < 0) {
                // The end of the stream is a valid terminator for the last value, but not for an empty one.
                if (builder.length() == 0) {
                    throw new EOFException("Unexpected end of the blueprint file");
                }

                return parseLong(builder.toString());
            }

            char c = (char) i;
            if (c == ',') {
                return parseLong(builder.toString());
            }

            builder.append(c);
        }
    }

    @Override
    public float readFloat() throws IOException {
        return (float) readDouble();
    }

    @Override
    public double readDouble() throws IOException {
        StringBuilder builder = new StringBuilder();

        while (true) {
            int i = reader.read();
            if (i < 0) {
                if (builder.length() == 0) {
                    throw new EOFException("Unexpected end of the blueprint file");
                }

                return parseDouble(builder.toString());
            }

            char c = (char) i;
            if (c == ',') {
                return parseDouble(builder.toString());
            }

            builder.append(c);
        }
    }

    @Override
    public String readLine() throws IOException {
        return null;
    }

    @Override
    public String readUTF() throws IOException {
        StringBuilder builder = new StringBuilder();

        char c = (char) readCharCode();

        if (c != '\"') {
            throw new IOException("String does not start with '\"' character");
        }

        while (true) {
            // reader.ready() must not be used here: it reports "no characters available right now", not the end of
            // the stream, so a slow stream would silently cut the string in half.
            c = (char) readCharCode();

            switch (c) {
                case '\\':
                    c = (char) readCharCode();

                    switch (c) {
                        case 'n':
                            builder.append('\n');
                            break;
                        case 'r':
                            builder.append('\r');
                            break;
                        case '\\':
                            builder.append('\\');
                            break;
                        case '\"':
                            builder.append('\"');
                            break;
                        default:
                            // Unknown escape: keep the character instead of dropping it.
                            builder.append(c);
                    }

                    break;
                case '"':
                    int i = reader.read();

                    if (i >= 0 && (char) i != ',') {
                        throw new IOException("Missing ',' at end of attribute");
                    }

                    return builder.toString();
                default:
                    builder.append(c);
            }
        }
    }

    @Override
    public void write(int b) throws IOException {}

    @Override
    public void write(byte[] b) throws IOException {}

    @Override
    public void write(byte[] b, int off, int len) throws IOException {}

    @Override
    public void writeBoolean(boolean v) throws IOException {
        if (v) {
            writeUTF("T");
        } else {
            writeUTF("F");
        }
    }

    @Override
    public void writeByte(int v) throws IOException {
        writeLong(v);
    }

    @Override
    public void writeShort(int v) throws IOException {
        writeLong(v);
    }

    @Override
    public void writeChar(int v) throws IOException {
        writeUTF(((char) v) + "");
    }

    @Override
    public void writeInt(int v) throws IOException {
        writeLong(v);
    }

    @Override
    public void writeLong(long v) throws IOException {
        handleWriteComma();

        writer.append(Long.toString(v));
    }

    @Override
    public void writeFloat(float v) throws IOException {
        writeDouble(v);
    }

    @Override
    public void writeDouble(double v) throws IOException {
        handleWriteComma();

        writer.append(Double.toString(v));
    }

    @Override
    public void writeBytes(String s) throws IOException {
        writeUTF(s);
    }

    @Override
    public void writeChars(String s) throws IOException {
        writeUTF(s);
    }

    @Override
    public void writeUTF(String s) throws IOException {
        handleWriteComma();

        writer.write("\"");

        for (char c : s.toCharArray()) {
            switch (c) {
                case '\n':
                    writer.write("\\n");
                    break;
                case '\r':
                    writer.write("\\r");
                    break;
                case '\"':
                    writer.write("\\\"");
                    break;
                case '\\':
                    writer.write("\\\\");
                    break;
                default:
                    writer.write(c);
                    break;
            }
        }

        writer.write("\"");
    }

    private void handleWriteComma() throws IOException {
        if (!isFirst) {
            writer.append(",");
        }

        isFirst = false;
    }
}
