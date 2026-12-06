import android.content.Context;
import android.content.res.Resources;
import android.content.res.XmlResourceParser;

import com.sevtinge.hyperceiler.dashboard.DashboardFragment;
import com.sevtinge.hyperceiler.hooker.SecurityCenterFragment;
import com.sevtinge.hyperceiler.prefs.XmlPreference;
import com.sevtinge.hyperceiler.search.SearchHelper;
import com.sevtinge.hyperceiler.search.data.ModEntity;

import java.io.StringReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.*;
import org.xml.sax.InputSource;

public class SearchRouteTest {
    private static final String ANDROID = "http://schemas.android.com/apk/res/android";
    private static final String APP = "http://schemas.android.com/apk/res-auto";
    private static final String XML_PREF = XmlPreference.class.getName();
    private static final String DASHBOARD = DashboardFragment.class.getName();

    public static class Explicit extends DashboardFragment {
        int xmlArgument;
        @Override public int getPreferenceScreenResId() { return xmlArgument != 0 ? xmlArgument : 6; }
    }

    public static class PureFragment extends DashboardFragment {
        @Override public int getPreferenceScreenResId() { return 5; }
    }

    private static String screen(String location, String content) {
        return "<PreferenceScreen xmlns:android=\"" + ANDROID + "\" xmlns:app=\"" + APP
            + "\" app:myLocation=\"@string/" + location + "\">" + content + "</PreferenceScreen>";
    }

    private static String pref(String key) {
        return "<Preference android:key=\"" + key + "\" android:title=\"@string/" + key + "\"/>";
    }

    private static String route(String tag, String fragment, String xml, String attrs) {
        return "<" + tag + (fragment == null ? "" : " android:fragment=\"" + fragment + "\"")
            + (xml == null ? "" : " app:inflatedXml=\"@xml/" + xml + "\"") + " " + attrs + "/>";
    }

    private static void check(boolean condition, String detail) {
        if (!condition) throw new AssertionError(detail);
    }

    private static List<ModEntity> indexed(Context context) {
        SearchHelper.initIndex(context, true);
        return SearchHelper.search(context, "all").rows();
    }

    private static ModEntity find(List<ModEntity> rows, String key, String fragment) {
        var matches = rows.stream().filter(row -> row.key.equals(key) && row.fragment.equals(fragment)).toList();
        check(matches.size() == 1, "Expected exactly one " + key + " in " + fragment + ", got " + matches.size());
        return matches.getFirst();
    }

    public static void main(String[] args) throws Exception {
        Path coreXml = Path.of(args[0]).resolve("library/core/src/main/res/xml");
        TestResources res = new TestResources();
        res.put(1, "headers", "<preference-headers xmlns:android=\"" + ANDROID + "\" xmlns:app=\"" + APP + "\">"
            + route("header", Explicit.class.getName(), "synthetic", "android:title=\"@string/test_group\"")
            + "</preference-headers>");
        Element headers = res.pages.get(1);
        Path homeXml = Path.of(args[0]).resolve("app/src/main/res/xml/settings_header.xml");
        Element securityHeader = Arrays.stream(elements(parse(Files.readString(homeXml)).getElementsByTagName("header")))
            .filter(header -> header.getAttributeNS(ANDROID, "fragment").equals(SecurityCenterFragment.class.getName()))
            .findFirst().orElseThrow();
        headers.insertBefore(headers.getOwnerDocument().importNode(securityHeader, true), headers.getFirstChild());
        res.put(2, "security_center", Files.readString(coreXml.resolve("security_center.xml")));
        res.put(3, "security_center_battery", Files.readString(coreXml.resolve("security_center_battery.xml")));
        res.put(4, "synthetic", screen("test_group", "<PreferenceCategory>"
            + route(XML_PREF, Explicit.class.getName(), "both", "android:title=\"@string/both\" android:key=\"menu_row\"")
            + route(XML_PREF, Explicit.class.getName(), "both", "")
            + route(XML_PREF, null, "both", "")
            + route("Preference", PureFragment.class.getName(), null,
                "android:title=\"@string/hidden_route\" android:key=\"hidden_route\" app:isPreferenceVisible=\"false\"")
            + route("Preference", null, "wrong", "")
            + pref("after_routes") + "</PreferenceCategory>"));
        res.put(5, "pure", screen("pure", pref("pure_item")));
        res.put(6, "wrong", screen("wrong", pref("wrong_item")));
        res.put(7, "both", screen("both", pref("both_item")
            + route(XML_PREF, null, "synthetic", "")
            + route(XML_PREF, Explicit.class.getName(), "both", "")
            + "<Preference android:title=\"@string/hidden\" android:key=\"hidden\" app:isPreferenceVisible=\"false\"/>"
            + pref("last_item")));

        Context context = new Context(res);
        List<ModEntity> rows = indexed(context);
        ModEntity battery = find(rows, "prefs_key_security_center_show_battery_temperature", DASHBOARD);
        check(battery.xmlResId == 3, "Battery result was not indexed on its child XML");
        check(battery.breadcrumbs.equals("security_center_hyperos/security_center_battery_title")
            && battery.groupName.equals("security_center_hyperos"), "Battery grouping/breadcrumb changed");
        ModEntity both = find(rows, "both_item", Explicit.class.getName());
        check(both.xmlResId == 7, "Explicit child indexed from the wrong XML");
        check(find(rows, "both_item", DASHBOARD).xmlResId == 7, "A different fragment can use the same XML");
        check(find(rows, "pure_item", PureFragment.class.getName()).xmlResId == 5, "Fragment-only child lost");
        check(rows.stream().noneMatch(row -> Set.of("hidden", "hidden_route", "wrong_item").contains(row.key)),
            "Hidden row or non-XmlPreference XML was indexed");
        check(find(rows, "last_item", Explicit.class.getName()).order == 4
            && find(rows, "after_routes", DASHBOARD).order == 5
            && find(rows, "menu_row", DASHBOARD).xmlResId == 4, "Order/parent preference indexing changed");
        check(indexed(context).size() == rows.size(), "Routes were not reset for the next scan");
        System.out.println("Search routes: PASS (battery child, explicit and pure fragments, repeat/cycle, order/visibility)");
    }

    private static Element parse(String xml) throws Exception {
        var factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        return factory.newDocumentBuilder().parse(new InputSource(new StringReader(xml))).getDocumentElement();
    }

    private static Element[] elements(NodeList nodes) {
        var elements = new Element[nodes.getLength()];
        for (int i = 0; i < nodes.getLength(); i++) elements[i] = (Element) nodes.item(i);
        return elements;
    }

    static class TestResources extends Resources {
        private final Map<Integer, Element> pages = new HashMap<>();
        private final Map<String, Integer> xmlIds = new HashMap<>();
        private final Map<String, Integer> stringIds = new HashMap<>();
        private final Map<Integer, String> strings = new HashMap<>();

        void put(int id, String name, String xml) throws Exception {
            pages.put(id, parse(xml));
            xmlIds.put(name, id);
        }

        private record Event(int type, Element element, int depth) {}

        @Override public XmlResourceParser getXml(int id) {
            List<Event> events = new ArrayList<>();
            events.add(new Event(XmlResourceParser.START_DOCUMENT, null, 0));
            appendEvents(events, Objects.requireNonNull(pages.get(id)), 1);
            events.add(new Event(XmlResourceParser.END_DOCUMENT, null, 0));
            return new XmlResourceParser() {
                private int index;
                public int getEventType() { return events.get(index).type; }
                public int next() { index++; return getEventType(); }
                public int getDepth() { return events.get(index).depth; }
                public String getName() { return events.get(index).element.getTagName(); }
                public String getAttributeValue(String ns, String name) {
                    Element element = events.get(index).element;
                    if (!element.hasAttributeNS(ns, name)) return null;
                    String value = element.getAttributeNS(ns, name);
                    if (value.startsWith("@xml/")) return "@" + xmlIds.get(value.substring(5));
                    if (value.startsWith("@string/")) {
                        int stringId = stringIds.computeIfAbsent(value, ref -> 100 + stringIds.size());
                        strings.put(stringId, value.substring(8));
                        return "@" + stringId;
                    }
                    return value;
                }
                public int getAttributeResourceValue(String ns, String name, int fallback) {
                    String value = getAttributeValue(ns, name);
                    return value != null && value.startsWith("@") ? Integer.parseInt(value.substring(1)) : fallback;
                }
                public void close() {}
            };
        }

        private void appendEvents(List<Event> events, Element element, int depth) {
            events.add(new Event(XmlResourceParser.START_TAG, element, depth));
            for (Node child = element.getFirstChild(); child != null; child = child.getNextSibling()) {
                if (child instanceof Element tag) appendEvents(events, tag, depth + 1);
            }
            events.add(new Event(XmlResourceParser.END_TAG, element, depth));
        }

        @Override public String getString(int id) { return strings.get(id); }
    }
}
