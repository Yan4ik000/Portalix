package dev.portalix.client.carry;

import static org.junit.jupiter.api.Assertions.*;

import java.util.function.ToIntBiFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;

class CarriedBlockLightTest {
  @Test void settledModelUsesTheSameFaceAndCornerSamplesAsTerrain() {
    var cell = new BlockPos(-2, 65, 3);
    var light = new CarriedBlockLight(CarriedBlockLightTest::gradient, cell, Vec3.atCenterOf(cell), null);
    for (var pos : BlockPos.betweenClosed(cell.offset(-1, -1, -1), cell.offset(1, 1, 1))) {
      for (var layer : LightLayer.values()) {
        assertEquals(gradient(layer, pos), light.brightness(layer, pos));
      }
    }
  }

  private static int gradient(LightLayer layer, BlockPos pos) {
    int value = pos.getX() + 2 * pos.getY() + 3 * pos.getZ();
    return (layer == LightLayer.BLOCK ? value : -value) & 15;
  }

  @Test void movingAcrossALightBoundaryChangesLayersIndependently() {
    ToIntBiFunction<LightLayer, BlockPos> boundary =
        (layer, pos) -> layer == LightLayer.SKY ? 9 : pos.getX() < 0 ? 2 : 14;
    for (int step = 0; step <= 12; step++) {
      double x = -.5 + step / 12.0;
      var center = new Vec3(x, 64.5, .5);
      var light = new CarriedBlockLight(boundary, BlockPos.ZERO, center, null);
      assertEquals(BlockPos.ZERO, light.base);
      assertEquals(2 + step, light.brightness(LightLayer.BLOCK, light.base));
      assertEquals(9, light.brightness(LightLayer.SKY, light.base));
      assertEquals((2 + step) << 4 | 9 << 20, CarriedBlockLight.atCenter(boundary, center));
    }
  }

  @Test void doubleChestUsesTheBrighterHalfForEachLayer() {
    int nearTorch = 14 << 4 | 4 << 20;
    int nearWindow = 3 << 4 | 11 << 20;
    int combined = 14 << 4 | 11 << 20;
    assertEquals(combined, CarriedBlockLight.combine(nearTorch, nearWindow));
    assertEquals(combined, CarriedBlockLight.combine(nearWindow, nearTorch));
  }

  @Test void turningModelSamplesItsCurrentHalfAndFaceInsteadOfTheDestination() {
    var feet = new Vec3(0, 64, .5);
    var offset = new Vec3(.5, 0, 0);
    var rotation = new Matrix4f().rotationY((float) Math.PI);
    var center = CarriedBlockLight.partCenter(feet, offset, rotation);
    var source = new BlockPos(10000, 32, -20000);
    var light = new CarriedBlockLight(CarriedBlockLightTest::gradient, source, center, rotation);
    var cell = new BlockPos(-1, 64, 0);
    for (var layer : LightLayer.values()) {
      assertEquals(gradient(layer, cell), light.brightness(layer, source));
      assertEquals(gradient(layer, cell.west()), light.brightness(layer, source.east()));
      assertEquals(gradient(layer, cell.north().east().above()),
          light.brightness(layer, source.south().west().above()));
    }
  }

  @Test void portalRotationMovesTheProbeWithTheHalfBlockAboveThePivot() {
    var rotation = new Matrix4f().rotationZ((float) (Math.PI / 2));
    var center = CarriedBlockLight.partCenter(new Vec3(20, 64.5, 4.5), Vec3.ZERO, rotation);
    var source = BlockPos.ZERO;
    var light = new CarriedBlockLight(CarriedBlockLightTest::gradient, source, center, rotation);
    var cell = new BlockPos(19, 64, 4);
    assertEquals(gradient(LightLayer.SKY, cell), light.brightness(LightLayer.SKY, source));
    assertEquals(gradient(LightLayer.SKY, cell.west()), light.brightness(LightLayer.SKY, source.above()));
  }
}
