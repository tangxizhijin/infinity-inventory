import java.nio.file.*;
import net.fabricmc.api.EnvType;
import net.fabricmc.loader.impl.launch.knot.Knot;

public class Launch {
  public static void main(String[] a) {
    try {
      Knot knot = new Knot(EnvType.CLIENT);
      var cl = knot.init(new String[0]);
      knot.addToClassPath(Path.of("tests").toAbsolutePath());
      Class.forName("probe.Probe", true, cl)
          .getMethod("run", boolean.class)
          .invoke(null, Boolean.parseBoolean(a[0]));
      System.out.println("PASS Litematica compatibility (printer=" + a[0] + ")");
      System.exit(0);
    } catch (Throwable t) {
      t.printStackTrace();
      System.exit(1);
    }
  }
}
