package dev.portalix.paper.mixin.bootstrap;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.List;
import net.minecraft.world.level.validation.ContentValidationException;
import net.minecraft.world.level.validation.DirectoryValidator;
import net.minecraft.world.level.validation.ForbiddenSymlinkInfo;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

@Mixin(value = DirectoryValidator.class, priority = 0)
abstract class DirectoryValidatorMixin {
  @Shadow public abstract List<ForbiddenSymlinkInfo> validateSymlink(Path path) throws IOException;

  // Horizon's plugin pack detector uses the newer one-step equivalent of PackDetector's link check.
  @Unique(silent = true)
  public @Nullable Path validateAndResolveLink(Path path, BasicFileAttributes attributes)
      throws IOException, ContentValidationException {
    if (!attributes.isSymbolicLink()) return null;
    var forbidden = validateSymlink(path);
    if (!forbidden.isEmpty()) throw new ContentValidationException(path, forbidden);
    return path.resolveSibling(Files.readSymbolicLink(path));
  }
}
