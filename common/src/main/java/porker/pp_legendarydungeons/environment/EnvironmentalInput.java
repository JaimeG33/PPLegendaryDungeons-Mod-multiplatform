package porker.pp_legendarydungeons.environment;

/**
 * Persistent secondary input for environmental interactions. Call the setter on
 * the server thread. Each receiver owns its reaction and any redstone logic.
 */
public interface EnvironmentalInput {
    String NBT_KEY = "pp_environmental_input";

    boolean getEnvironmentalInput();

    void setEnvironmentalInput(boolean powered);
}
