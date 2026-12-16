package de.vw.mib.bap.datatypes;

/** Recording serializer for host tests only. */
public class BAPString {
    public String value;
    public void setContent(String s) { value = s; }
    public void setEmptyString() { value = ""; }
}
