// Minimal stand-in for the isolated storage test. Never included in the APK.
package android.content;
public interface SharedPreferences{
 String getString(String k,String def); Editor edit();
 interface Editor{
  Editor remove(String k);Editor putString(String k,String value);boolean commit();void apply();
 }
}
