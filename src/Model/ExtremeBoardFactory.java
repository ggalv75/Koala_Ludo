package Model;

/**
 * Concrete creator in the Factory Method design pattern
 * responsible for providing the Extreme board layout.
 *
 * Extreme reuses the fixed geometry and movement routes
 * of the Hard board while maintaining its own difficulty.
 */
final class ExtremeBoardFactory extends BoardFactory {
    @Override
    protected BoardLayout createLayout() {
        return new HardBoardLayout();
    }
}