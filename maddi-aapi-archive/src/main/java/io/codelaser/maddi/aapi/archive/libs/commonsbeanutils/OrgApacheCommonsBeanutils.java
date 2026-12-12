package io.codelaser.maddi.aapi.archive.libs.commonsbeanutils;

import io.codelaser.maddi.annotation.Modified;
import io.codelaser.maddi.annotation.NotModified;

/**
 * commons-beanutils 1.7.0, the version commons-configuration 1.4 declares: its two static facades (COMMONSBEANUTILS.md).
 * The bean they take is declared {@code Object}, which the JDK hints make {@code @ImmutableContainer(hc = true)}: a
 * method without hints would leave it unmodified (CodeLaser/maddi-mod#230). They reach the bean by reflection, so
 * the hints say per method what that reflection does: a setter writes the bean, a getter reads it.
 */
public class OrgApacheCommonsBeanutils {
    public static final String PACKAGE_NAME = "org.apache.commons.beanutils";

    //public class org.apache.commons.beanutils.BeanUtils
    // set*/copyProperty/populate call the bean's setters; copyProperties writes its first argument (the destination)
    // from its second; get*, describe and cloneBean call its getters
    class BeanUtils$ {
        static Object cloneBean(@NotModified Object bean) { return null; }
        static void copyProperties(@Modified Object dest, @NotModified Object orig) { }
        static void copyProperty(@Modified Object bean, String name, @NotModified Object value) { }
        static java.util.Map describe(@NotModified Object bean) { return null; }
        static String[] getArrayProperty(@NotModified Object bean, String name) { return null; }
        static String getIndexedProperty(@NotModified Object bean, String name) { return null; }
        static String getIndexedProperty(@NotModified Object bean, String name, int index) { return null; }
        static String getMappedProperty(@NotModified Object bean, String name) { return null; }
        static String getMappedProperty(@NotModified Object bean, String name, String key) { return null; }
        static String getNestedProperty(@NotModified Object bean, String name) { return null; }
        static String getProperty(@NotModified Object bean, String name) { return null; }
        static String getSimpleProperty(@NotModified Object bean, String name) { return null; }
        static void populate(@Modified Object bean, @NotModified java.util.Map properties) { }
        static void setProperty(@Modified Object bean, String name, @NotModified Object value) { }
    }

    //public class org.apache.commons.beanutils.PropertyUtils
    // as BeanUtils, without conversion: the value set is stored in the bean as it is, not copied
    class PropertyUtils$ {
        static void copyProperties(@Modified Object dest, @NotModified Object orig) { }
        static java.util.Map describe(@NotModified Object bean) { return null; }
        static Object getIndexedProperty(@NotModified Object bean, String name) { return null; }
        static Object getIndexedProperty(@NotModified Object bean, String name, int index) { return null; }
        static Object getMappedProperty(@NotModified Object bean, String name) { return null; }
        static Object getMappedProperty(@NotModified Object bean, String name, String key) { return null; }
        static Object getNestedProperty(@NotModified Object bean, String name) { return null; }
        static Object getProperty(@NotModified Object bean, String name) { return null; }
        static java.beans.PropertyDescriptor getPropertyDescriptor(@NotModified Object bean, String name) { return null; }
        static java.beans.PropertyDescriptor[] getPropertyDescriptors(@NotModified Object bean) { return null; }
        static Class getPropertyEditorClass(@NotModified Object bean, String name) { return null; }
        static Class getPropertyType(@NotModified Object bean, String name) { return null; }
        static Object getSimpleProperty(@NotModified Object bean, String name) { return null; }
        static boolean isReadable(@NotModified Object bean, String name) { return false; }
        static boolean isWriteable(@NotModified Object bean, String name) { return false; }
        static void setIndexedProperty(@Modified Object bean, String name, Object value) { }
        static void setIndexedProperty(@Modified Object bean, String name, int index, Object value) { }
        static void setMappedProperty(@Modified Object bean, String name, Object value) { }
        static void setMappedProperty(@Modified Object bean, String name, String key, Object value) { }
        static void setNestedProperty(@Modified Object bean, String name, Object value) { }
        static void setProperty(@Modified Object bean, String name, Object value) { }
        static void setSimpleProperty(@Modified Object bean, String name, Object value) { }
    }
}
