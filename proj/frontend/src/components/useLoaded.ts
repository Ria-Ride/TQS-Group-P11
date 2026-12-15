import { useEffect, useState } from "react";

/**
 * What `load` gives, or null until then and if it fails: for extras a page works without. `load`
 * must be a function that stays the same between renders, such as one of src/api.
 */
export function useLoaded<T>(load: (token: string) => Promise<T>, token: string): T | null {
  const [loaded, setLoaded] = useState<T | null>(null);
  useEffect(() => {
    let active = true;
    load(token)
      .then((result) => {
        if (active) setLoaded(result);
      })
      .catch(() => {
        // the page is complete without it; an expired session is handled by the shell
      });
    return () => {
      active = false;
    };
  }, [load, token]);
  return loaded;
}
