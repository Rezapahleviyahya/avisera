# 0005: Login and read-only project access

Status: accepted, 2027-01-01

- One password and a session cookie (HttpOnly, SameSite=Strict), checked by a servlet filter. Move to
  Spring Security if more users or roles are needed.
- Tools: list_files, search, read_file. Visibility is what `git ls-files` returns (not ignored), minus
  secret-looking names, checked again on the real path.
- The user agreed that cloud models receive the files they read.
- Tool replies are not streamed; the chat shows each step instead.

Next: writing files with diff approval, then running commands in an isolated container.
