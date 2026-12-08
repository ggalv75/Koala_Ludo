package Model;

/**
 * Concrete creator in the Factory Method design pattern
 * responsible for providing the Hard board layout.
 */
final class HardBoardFactory extends BoardFactory {

    @Override
    protected BoardLayout createLayout() {
        return new HardBoardLayout();
    }
}
